package com.tombad.tempmail.data

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

class MailTmRepository(private val api: MailTmApi = MailTmClient.api) {
    suspend fun fetchDomains(): List<Domain> {
        return api.getDomains().member.filter { it.isActive }
    }

    suspend fun createMailbox(
        name: String,
        domain: String,
    ): Mailbox {
        val address = "$name@$domain"
        val password = randomPassword()
        val account = api.createAccount(CreateAccountRequest(address, password))
        val token = api.getToken(TokenRequest(address, password)).token
        return Mailbox(account.id, address, password, token, account.createdAt)
    }

    suspend fun fetchMessages(mailbox: Mailbox): List<MailMessage> {
        return api.getMessages("Bearer ${mailbox.token}").member
    }

    suspend fun fetchMessageDetail(
        mailbox: Mailbox,
        id: String,
    ): MessageDetail {
        return api.getMessage("Bearer ${mailbox.token}", id)
    }

    suspend fun deleteMailbox(mailbox: Mailbox) {
        api.deleteAccount("Bearer ${mailbox.token}", mailbox.id)
    }

    suspend fun deleteMessage(
        mailbox: Mailbox,
        id: String,
    ) {
        api.deleteMessage("Bearer ${mailbox.token}", id)
    }

    suspend fun relogin(mailbox: Mailbox): Mailbox {
        val token = api.getToken(TokenRequest(mailbox.address, mailbox.password)).token
        return mailbox.copy(token = token)
    }

    suspend fun markSeen(
        mailbox: Mailbox,
        id: String,
    ) {
        api.markSeen("Bearer ${mailbox.token}", id, SeenRequest(true))
    }

    fun randomName(): String {
        return when ((0..3).random()) {
            0 -> firstNames.random() + (10..9999).random()
            1 -> firstNames.random() + "_" + (10..999).random()
            2 -> randomLetters((5..8).random()) + (10..999).random()
            else -> firstNames.random() + randomLetters(2) + (10..999).random()
        }
    }

    private fun randomLetters(count: Int): String {
        val letters = "abcdefghijklmnopqrstuvwxyz"
        return (1..count).map { letters.random() }.joinToString("")
    }

    companion object {
        private val firstNames =
            listOf(
                "ahmed", "mohamed", "mahmoud", "hassan", "ali", "omar", "mostafa",
                "karim", "nader", "galal", "tarek", "samir", "youssef", "khaled",
                "ibrahim", "asmaa", "bakiza", "mona", "sara", "eman", "nour",
                "huda", "amr", "sherif", "walid", "reda", "fathy", "adel", "salah",
            )
    }

    fun isExpired(
        mailbox: Mailbox,
        expiryDays: Int,
    ): Boolean {
        val createdAt = mailbox.createdAt ?: return false
        return try {
            val parser = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.getDefault())
            val created = parser.parse(createdAt) ?: return false
            val ageMs = Date().time - created.time
            ageMs > TimeUnit.DAYS.toMillis(expiryDays.toLong())
        } catch (e: Exception) {
            false
        }
    }

    private fun randomPassword(): String {
        val chars = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789"
        return (1..16).map { chars.random() }.joinToString("")
    }
}
