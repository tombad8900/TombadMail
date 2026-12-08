package com.tombad.tempmail.service

import android.app.assist.AssistStructure
import android.os.Build
import android.os.CancellationSignal
import android.service.autofill.AutofillService
import android.service.autofill.Dataset
import android.service.autofill.FillCallback
import android.service.autofill.FillRequest
import android.service.autofill.FillResponse
import android.service.autofill.SaveCallback
import android.service.autofill.SaveRequest
import android.view.View
import android.view.autofill.AutofillId
import android.view.autofill.AutofillValue
import android.widget.RemoteViews
import androidx.annotation.RequiresApi
import com.tombad.tempmail.data.GmailAliasStore
import com.tombad.tempmail.data.MailboxStore
import com.tombad.tempmail.data.toMailbox

// Offers the active temp mailbox in any browser's email field: one tap
// fills it, no copy-paste round trip to the app. Only email fields are
// offered, and only the active mailbox address — nothing else.
@RequiresApi(Build.VERSION_CODES.O)
class TempMailAutofillService : AutofillService() {
    override fun onFillRequest(
        request: FillRequest,
        cancellationSignal: CancellationSignal,
        callback: FillCallback,
    ) {
        val email =
            activeEmail() ?: run {
                callback.onSuccess(null)
                return
            }
        val structure =
            request.fillContexts.lastOrNull()?.structure ?: run {
                callback.onSuccess(null)
                return
            }
        val emailFields = findEmailFields(structure)
        if (emailFields.isEmpty()) {
            callback.onSuccess(null)
            return
        }
        val presentation =
            RemoteViews(packageName, android.R.layout.simple_list_item_1).apply {
                setTextViewText(android.R.id.text1, email)
            }
        val response =
            FillResponse.Builder().apply {
                for (field in emailFields) {
                    addDataset(
                        Dataset.Builder(presentation)
                            .setValue(field, AutofillValue.forText(email))
                            .build(),
                    )
                }
            }.build()
        callback.onSuccess(response)
    }

    override fun onSaveRequest(
        request: SaveRequest,
        callback: SaveCallback,
    ) {
        // Temp mail is throwaway by design; never save anything.
        callback.onSuccess()
    }

    private fun activeEmail(): String? {
        val store = MailboxStore(this)
        val activeId = store.activeId()
        val mailboxes = store.loadMailboxes()
        mailboxes.find { it.id == activeId }?.let { return it.address }
        val aliases = GmailAliasStore(this).loadAliases()
        aliases.map { it.toMailbox() }.find { it.id == activeId }?.let { return it.address }
        return mailboxes.firstOrNull()?.address
            ?: aliases.firstOrNull()?.toMailbox()?.address
    }

    private fun findEmailFields(structure: AssistStructure): List<AutofillId> {
        val found = mutableListOf<AutofillId>()
        for (i in 0 until structure.windowNodeCount) {
            collectEmailFields(structure.getWindowNodeAt(i).rootViewNode, found)
        }
        return found
    }

    private fun collectEmailFields(
        node: AssistStructure.ViewNode,
        found: MutableList<AutofillId>,
    ) {
        val hints = node.autofillHints
        val isEmailField =
            (hints?.any { it == View.AUTOFILL_HINT_EMAIL_ADDRESS } == true) ||
                (
                    node.htmlInfo?.attributes?.any {
                        it.first == "type" && it.second == "email"
                    } == true
                ) ||
                (node.inputType and android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS != 0)
        if (isEmailField) {
            node.autofillId?.let { found.add(it) }
        }
        for (i in 0 until node.childCount) {
            node.getChildAt(i)?.let { collectEmailFields(it, found) }
        }
    }
}
