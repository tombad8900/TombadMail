package com.tombad.tempmail.ui

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.view.autofill.AutofillManager
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.android.gms.auth.UserRecoverableAuthException
import com.google.android.gms.auth.api.signin.GoogleSignInAccount
import com.tombad.tempmail.data.Domain
import com.tombad.tempmail.data.GmailAlias
import com.tombad.tempmail.data.GmailAliasStore
import com.tombad.tempmail.data.GmailAuth
import com.tombad.tempmail.data.GmailRepository
import com.tombad.tempmail.data.MailMessage
import com.tombad.tempmail.data.MailTmRepository
import com.tombad.tempmail.data.Mailbox
import com.tombad.tempmail.data.MailboxExpiry
import com.tombad.tempmail.data.MailboxStore
import com.tombad.tempmail.data.MessageDetail
import com.tombad.tempmail.data.SettingsStore
import com.tombad.tempmail.data.isGmail
import com.tombad.tempmail.data.toMailbox
import com.tombad.tempmail.work.MailListenerService
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import retrofit2.HttpException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class InboxItem(
    val message: MailMessage,
    val mailbox: Mailbox,
)

enum class CreateKind {
    MAILTM,
    GMAIL_DOTS,
    GMAIL_PLUS,
}

class MailViewModel(application: Application) : AndroidViewModel(application) {
    private val store = MailboxStore(application)
    private val settings = SettingsStore(application)
    private val repo = MailTmRepository()
    private val gmailStore = GmailAliasStore(application)
    private val gmailRepo = GmailRepository(application)

    var mailboxes by mutableStateOf(store.loadMailboxes())
        private set
    var gmailAliases by mutableStateOf(gmailStore.loadAliases())
        private set
    var activeMailbox by mutableStateOf<Mailbox?>(null)
        private set
    var messages by mutableStateOf<List<InboxItem>>(emptyList())
        private set
    var inboxFilter by mutableStateOf<Mailbox?>(null)
        private set
    private var pendingMessageId: String? = null

    val allMailboxes: List<Mailbox>
        get() = mailboxes + gmailAliases.map { it.toMailbox() }

    val visibleMessages: List<InboxItem>
        get() {
            val filter = inboxFilter ?: return messages
            return messages.filter { it.mailbox.id == filter.id }
        }
    var isLoading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var nameInput by mutableStateOf("")
        private set
    var selectedMessage by mutableStateOf<MessageDetail?>(null)
        private set
    var mailboxToDelete by mutableStateOf<Mailbox?>(null)
        private set
    var showDeleteAllConfirm by mutableStateOf(false)
        private set
    var showSettings by mutableStateOf(false)
        private set
    var expiryDays by mutableStateOf(settings.expiryDays)
        private set
    var domains by mutableStateOf<List<Domain>>(emptyList())
        private set
    var selectedDomain by mutableStateOf<String?>(null)
        private set
    var showDomainPicker by mutableStateOf(false)
        private set
    var createKind by mutableStateOf(CreateKind.MAILTM)
        private set

    // Hours until a newly created mailbox deletes itself; null = never.
    var selfDestructHours by mutableStateOf<Int?>(null)
        private set
    var autofillEnabled by mutableStateOf(false)
        private set
    var gmailAccountEmail by mutableStateOf<String?>(null)
        private set
    var gmailSignInRequest by mutableStateOf(false)
        private set
    var gmailAuthIntent by mutableStateOf<Intent?>(null)
        private set
    private var gmailAccount: GoogleSignInAccount? = null

    val gmailSignedIn: Boolean
        get() = gmailAccount != null

    val createTargetLabel: String
        get() =
            when (createKind) {
                CreateKind.MAILTM -> "@${selectedDomain ?: "..."}"
                CreateKind.GMAIL_DOTS -> "Gmail — طبيعي (نقط)"
                CreateKind.GMAIL_PLUS -> "Gmail — مسمّى (+اسم)"
            }

    init {
        gmailAccount = GmailAuth.lastSignedInAccount(getApplication())
        gmailAccountEmail = gmailAccount?.email
        val all = allMailboxes
        activeMailbox = all.find { it.id == store.activeId() } ?: all.firstOrNull()
        loadDomains()
        viewModelScope.launch { checkExpiredMailboxes() }
        if (all.isNotEmpty()) {
            refresh()
            MailListenerService.start(getApplication())
        }
    }

    private suspend fun checkExpiredMailboxes() {
        val anyLeft = MailboxExpiry.deleteExpired(getApplication())
        mailboxes = store.loadMailboxes()
        gmailAliases = gmailStore.loadAliases()
        val all = allMailboxes
        if (activeMailbox?.let { box -> all.none { it.id == box.id } } == true) {
            activeMailbox = all.firstOrNull()
            store.setActiveId(activeMailbox?.id)
            messages = emptyList()
        }
        if (inboxFilter?.let { filter -> all.none { it.id == filter.id } } == true) {
            inboxFilter = activeMailbox
        }
        if (!anyLeft) {
            MailListenerService.stop(getApplication())
        }
    }

    fun selectSelfDestruct(hours: Int?) {
        selfDestructHours = hours
    }

    private fun newExpiresAt(): Long? {
        val hours = selfDestructHours ?: return null
        return System.currentTimeMillis() + hours * 3_600_000L
    }

    fun refreshAutofillStatus(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            autofillEnabled = false
            return
        }
        val manager = context.getSystemService(AutofillManager::class.java)
        autofillEnabled = manager?.autofillServiceComponentName?.packageName == context.packageName
    }

    fun onNameInputChange(value: String) {
        nameInput = value
        error = null
    }

    fun openSettings() {
        showSettings = true
    }

    fun closeSettings() {
        showSettings = false
    }

    fun loadDomains() {
        viewModelScope.launch {
            try {
                val list = repo.fetchDomains()
                domains = list
                if (selectedDomain == null) {
                    selectedDomain = list.firstOrNull()?.domain
                }
            } catch (e: Exception) {
                // Keep previous selection; creation will retry fetching.
            }
        }
    }

    fun openDomainPicker() {
        showDomainPicker = true
        if (domains.isEmpty()) {
            loadDomains()
        }
    }

    fun closeDomainPicker() {
        showDomainPicker = false
    }

    fun selectDomain(domain: String) {
        selectedDomain = domain
        createKind = CreateKind.MAILTM
        showDomainPicker = false
    }

    fun selectCreateKind(kind: CreateKind) {
        createKind = kind
        showDomainPicker = false
        error = null
    }

    fun requestGmailSignIn() {
        gmailSignInRequest = true
    }

    fun consumeGmailSignInRequest() {
        gmailSignInRequest = false
    }

    fun consumeGmailAuthIntent() {
        gmailAuthIntent = null
    }

    fun onGmailSignedIn(account: GoogleSignInAccount) {
        gmailAccount = account
        gmailAccountEmail = account.email
        viewModelScope.launch {
            for (alias in gmailAliases) {
                gmailRepo.createArchiveFilter(account, alias)
            }
            MailListenerService.start(getApplication())
            refresh()
        }
    }

    fun onGmailSignInFailed() {
        error = "تسجيل دخول جيميل اتلغى"
    }

    fun signOutGmail() {
        val context = getApplication<Application>()
        GmailAuth.signOut(context) {
            gmailAccount = null
            gmailAccountEmail = null
            if (activeMailbox?.isGmail == true) {
                activeMailbox = mailboxes.firstOrNull()
                inboxFilter = activeMailbox
                store.setActiveId(activeMailbox?.id)
            }
            refresh()
        }
    }

    fun refresh() {
        if (allMailboxes.isEmpty()) return
        viewModelScope.launch {
            isLoading = true
            error = null
            checkExpiredMailboxes()
            if (allMailboxes.isEmpty()) {
                messages = emptyList()
                isLoading = false
                return@launch
            }
            // Messages the user already saw in a previous refresh: mark them
            // as notified, so the background service never notifies for mail
            // the user already saw. New arrivals stay un-notified.
            val previouslySeenIds = messages.map { it.message.id }.toSet()
            var failures = 0
            var sources = 0
            val mailItems =
                coroutineScope {
                    mailboxes.map { mailbox ->
                        sources++
                        async {
                            try {
                                repo.fetchMessages(mailbox).map { InboxItem(it, mailbox) }
                            } catch (e: Exception) {
                                failures++
                                emptyList()
                            }
                        }
                    }.awaitAll().flatten()
                }
            val gmailItems =
                coroutineScope {
                    val account = gmailAccount
                    if (account == null) {
                        emptyList()
                    } else {
                        gmailAliases.map { alias ->
                            sources++
                            async {
                                try {
                                    val mailbox = alias.toMailbox()
                                    val seenIds = settings.seenGmailIds(mailbox.id)
                                    gmailRepo.fetchAliasMessages(account, alias).map {
                                        val seen = it.seen || it.id in seenIds
                                        InboxItem(it.copy(seen = seen), mailbox)
                                    }
                                } catch (e: UserRecoverableAuthException) {
                                    gmailAuthIntent = e.intent
                                    failures++
                                    emptyList()
                                } catch (e: Exception) {
                                    failures++
                                    emptyList()
                                }
                            }
                        }.awaitAll().flatten()
                    }
                }
            val all = mailItems + gmailItems
            if (sources > 0 && failures == sources) {
                error = "مش قادر أجيب الرسايل، اتأكد من النت وجرّب تاني"
                isLoading = false
                return@launch
            }
            messages = all.sortedByDescending { it.message.createdAt }
            for (mailbox in mailboxes) {
                val ids =
                    all.filter {
                        it.mailbox.id == mailbox.id && it.message.id in previouslySeenIds
                    }.map { it.message.id }
                val notified = settings.notifiedIds(mailbox.id)
                settings.setNotifiedIds(mailbox.id, notified + ids)
            }
            for (alias in gmailAliases) {
                val mailbox = alias.toMailbox()
                val ids =
                    all.filter {
                        it.mailbox.id == mailbox.id && it.message.id in previouslySeenIds
                    }.map { it.message.id }
                val notified = settings.notifiedIds(mailbox.id)
                settings.setNotifiedIds(mailbox.id, notified + ids)
            }
            isLoading = false
            pendingMessageId?.let { id ->
                pendingMessageId = null
                messages.find { it.message.id == id }?.let { openMessage(it) }
            }
        }
    }

    fun openMailboxMessage(
        mailboxId: String,
        messageId: String?,
    ) {
        val mailbox = allMailboxes.find { it.id == mailboxId } ?: return
        activeMailbox = mailbox
        store.setActiveId(mailbox.id)
        inboxFilter = mailbox
        pendingMessageId = messageId
        refresh()
    }

    fun createMailbox(random: Boolean) {
        when (createKind) {
            CreateKind.MAILTM -> createMailTmMailbox(random)
            CreateKind.GMAIL_DOTS -> createGmailDotsAlias()
            CreateKind.GMAIL_PLUS -> createGmailPlusAlias(random)
        }
    }

    private fun createMailTmMailbox(random: Boolean) {
        val name =
            if (random) {
                repo.randomName()
            } else {
                nameInput.trim().lowercase()
            }
        if (name.isBlank()) {
            error = "اكتب اسم للإيميل الأول"
            return
        }
        if (!name.matches(Regex("^[a-z0-9._-]+$"))) {
            error = "الاسم لازم يكون حروف إنجليزية وأرقام بس"
            return
        }
        viewModelScope.launch {
            isLoading = true
            error = null
            try {
                val domain =
                    selectedDomain
                        ?: repo.fetchDomains().firstOrNull()?.domain
                if (domain == null) {
                    error = "مش قادر أوصل للخدمة دلوقتي"
                    return@launch
                }
                val mailbox = repo.createMailbox(name, domain).copy(expiresAt = newExpiresAt())
                mailboxes = mailboxes + mailbox
                activeMailbox = mailbox
                inboxFilter = mailbox
                store.saveMailboxes(mailboxes)
                store.setActiveId(mailbox.id)
                nameInput = ""
                MailListenerService.start(getApplication())
                refresh()
            } catch (e: HttpException) {
                error =
                    if (e.code() == 422 || e.code() == 400) {
                        "الاسم ده مستخدم، جرّب اسم تاني"
                    } else {
                        "حصل خطأ (${e.code()})، جرّب تاني"
                    }
            } catch (e: Exception) {
                error = "مش قادر أوصل للخدمة، اتأكد من النت وجرّب تاني"
            } finally {
                isLoading = false
            }
        }
    }

    private fun createGmailDotsAlias() {
        val account =
            gmailAccount ?: run {
                error = "سجّل دخول بجيميل الأول"
                gmailSignInRequest = true
                return
            }
        val base =
            account.email?.substringBefore("@") ?: run {
                error = "مش قادر أقرا بريدك"
                return
            }
        viewModelScope.launch {
            isLoading = true
            error = null
            val existing = gmailAliases.map { it.address }
            val address = GmailAliasStore.randomDotsVariant(base, existing)
            val alias = GmailAlias(address, "dots", null, nowIso(), newExpiresAt())
            gmailAliases = gmailAliases + alias
            gmailStore.saveAliases(gmailAliases)
            val mailbox = alias.toMailbox()
            activeMailbox = mailbox
            inboxFilter = mailbox
            store.setActiveId(mailbox.id)
            nameInput = ""
            gmailRepo.createArchiveFilter(account, alias)
            MailListenerService.start(getApplication())
            isLoading = false
            refresh()
        }
    }

    private fun createGmailPlusAlias(random: Boolean) {
        val account =
            gmailAccount ?: run {
                error = "سجّل دخول بجيميل الأول"
                gmailSignInRequest = true
                return
            }
        val base =
            account.email?.substringBefore("@") ?: run {
                error = "مش قادر أقرا بريدك"
                return
            }
        val tag =
            if (random) {
                repo.randomName()
            } else {
                nameInput.trim().lowercase()
            }
        if (tag.isBlank()) {
            error = "اكتب اسم للقب الأول"
            return
        }
        if (!tag.matches(Regex("^[a-z0-9._-]+$"))) {
            error = "الاسم لازم يكون حروف إنجليزية وأرقام بس"
            return
        }
        val address = GmailAliasStore.plusAddress(base, tag)
        if (gmailAliases.any { it.address == address }) {
            error = "اللقب ده مستخدم، جرّب اسم تاني"
            return
        }
        viewModelScope.launch {
            isLoading = true
            error = null
            val alias = GmailAlias(address, "plus", tag, nowIso(), newExpiresAt())
            gmailAliases = gmailAliases + alias
            gmailStore.saveAliases(gmailAliases)
            val mailbox = alias.toMailbox()
            activeMailbox = mailbox
            inboxFilter = mailbox
            store.setActiveId(mailbox.id)
            nameInput = ""
            gmailRepo.createArchiveFilter(account, alias)
            MailListenerService.start(getApplication())
            isLoading = false
            refresh()
        }
    }

    private fun nowIso(): String {
        val format = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        format.timeZone = TimeZone.getTimeZone("UTC")
        return format.format(Date())
    }

    fun copyAddress(context: Context) {
        val address = activeMailbox?.address ?: return
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("email", address))
        Toast.makeText(context, "تم النسخ", Toast.LENGTH_SHORT).show()
    }

    fun askDeleteMailbox(mailbox: Mailbox?) {
        mailboxToDelete = mailbox
    }

    fun cancelDeleteMailbox() {
        mailboxToDelete = null
    }

    fun confirmDeleteMailbox() {
        val mailbox = mailboxToDelete ?: return
        if (mailbox.isGmail) {
            gmailAliases = gmailAliases.filter { it.address != mailbox.address }
            gmailStore.saveAliases(gmailAliases)
            settings.clearNotifiedIds(mailbox.id)
            settings.setSeenGmailIds(mailbox.id, emptySet())
            if (activeMailbox?.id == mailbox.id) {
                activeMailbox = allMailboxes.firstOrNull()
                store.setActiveId(activeMailbox?.id)
                messages = emptyList()
            }
            if (inboxFilter?.id == mailbox.id) {
                inboxFilter = activeMailbox
            }
            mailboxToDelete = null
            if (allMailboxes.isEmpty()) {
                MailListenerService.stop(getApplication())
            } else {
                MailListenerService.start(getApplication())
            }
            if (activeMailbox != null) {
                refresh()
            }
            return
        }
        viewModelScope.launch {
            isLoading = true
            try {
                repo.deleteMailbox(mailbox)
            } catch (e: Exception) {
                // Server delete failed, still remove it locally.
            }
            mailboxes = mailboxes - mailbox
            store.saveMailboxes(mailboxes)
            settings.clearNotifiedIds(mailbox.id)
            if (activeMailbox?.id == mailbox.id) {
                activeMailbox = allMailboxes.firstOrNull()
                store.setActiveId(activeMailbox?.id)
                messages = emptyList()
            }
            if (inboxFilter?.id == mailbox.id) {
                inboxFilter = activeMailbox
            }
            mailboxToDelete = null
            isLoading = false
            if (allMailboxes.isEmpty()) {
                MailListenerService.stop(getApplication())
            } else {
                MailListenerService.start(getApplication())
            }
            if (activeMailbox != null) {
                refresh()
            }
        }
    }

    fun switchMailbox(mailbox: Mailbox) {
        activeMailbox = mailbox
        store.setActiveId(mailbox.id)
        inboxFilter = mailbox
        refresh()
    }

    fun showAllMailboxes() {
        inboxFilter = null
        refresh()
    }

    fun openMessage(item: InboxItem) {
        viewModelScope.launch {
            try {
                if (item.mailbox.isGmail) {
                    val account =
                        gmailAccount ?: run {
                            error = "سجّل دخول بجيميل الأول"
                            return@launch
                        }
                    val alias =
                        gmailAliases.find { it.address == item.mailbox.address } ?: return@launch
                    selectedMessage = gmailRepo.fetchMessageDetail(account, alias, item.message.id)
                    val seenIds = settings.seenGmailIds(item.mailbox.id) + item.message.id
                    settings.setSeenGmailIds(item.mailbox.id, seenIds)
                } else {
                    selectedMessage = repo.fetchMessageDetail(item.mailbox, item.message.id)
                    repo.markSeen(item.mailbox, item.message.id)
                }
                messages =
                    messages.map {
                        if (it.message.id == item.message.id && it.mailbox.id == item.mailbox.id) {
                            it.copy(message = it.message.copy(seen = true))
                        } else {
                            it
                        }
                    }
            } catch (e: UserRecoverableAuthException) {
                gmailAuthIntent = e.intent
                error = "محتاج تأكيد دخول جيميل من جديد"
            } catch (e: Exception) {
                error = "مش قادر أفتح الرسالة"
            }
        }
    }

    fun closeMessage() {
        selectedMessage = null
    }

    fun askDeleteAllMessages() {
        if (activeMailbox != null && activeMailbox?.isGmail != true) {
            showDeleteAllConfirm = true
        }
    }

    fun cancelDeleteAllMessages() {
        showDeleteAllConfirm = false
    }

    fun confirmDeleteAllMessages() {
        val mailbox = activeMailbox ?: return
        if (mailbox.isGmail) return
        viewModelScope.launch {
            showDeleteAllConfirm = false
            isLoading = true
            try {
                val current = repo.fetchMessages(mailbox)
                for (message in current) {
                    try {
                        repo.deleteMessage(mailbox, message.id)
                    } catch (e: Exception) {
                        // Keep going with the rest.
                    }
                }
                messages = emptyList()
            } catch (e: Exception) {
                error = "مش قادر أمسح الرسايل دلوقتي"
            } finally {
                isLoading = false
            }
        }
    }

    fun updateExpiryDays(days: Int) {
        settings.expiryDays = days
        expiryDays = days
    }
}
