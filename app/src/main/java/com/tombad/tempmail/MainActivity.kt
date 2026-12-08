package com.tombad.tempmail

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.tombad.tempmail.data.GmailAliasStore
import com.tombad.tempmail.data.GmailAuth
import com.tombad.tempmail.data.MailboxStore
import com.tombad.tempmail.ui.HomeScreen
import com.tombad.tempmail.ui.MailViewModel
import com.tombad.tempmail.ui.theme.TempMailTheme

class MainActivity : ComponentActivity() {
    private val viewModel: MailViewModel by viewModels()

    private val gmailSignInLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == RESULT_OK) {
                try {
                    val account = GoogleSignIn.getSignedInAccountFromIntent(result.data).result
                    viewModel.onGmailSignedIn(account)
                } catch (e: Exception) {
                    viewModel.onGmailSignInFailed()
                }
            } else {
                viewModel.onGmailSignInFailed()
            }
        }

    private val gmailAuthLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
            // User handled the consent screen; retry silently on next refresh.
            viewModel.refresh()
        }

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {
            // Result is read again from Settings; nothing to do here.
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val mailboxId = intent.getStringExtra("mailbox_id")
        val messageId = intent.getStringExtra("message_id")
        if (mailboxId != null) {
            viewModel.openMailboxMessage(mailboxId, messageId)
        }
        requestNotificationPermissionIfNeeded()
        setContent {
            TempMailTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    HomeScreen(viewModel)
                    LaunchedEffect(viewModel.gmailSignInRequest) {
                        if (viewModel.gmailSignInRequest) {
                            viewModel.consumeGmailSignInRequest()
                            gmailSignInLauncher.launch(GmailAuth.signInIntent(this@MainActivity))
                        }
                    }
                    LaunchedEffect(viewModel.gmailAuthIntent) {
                        viewModel.gmailAuthIntent?.let { intent ->
                            viewModel.consumeGmailAuthIntent()
                            gmailAuthLauncher.launch(intent)
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshAutofillStatus(this)
    }

    // Notifications are the point of the app (verification codes), so ask
    // once on launch when there is a mailbox to watch. If the user denies,
    // the system will not show the dialog again; Settings has a manual path.
    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val hasMailbox =
            MailboxStore(this).loadMailboxes().isNotEmpty() ||
                GmailAliasStore(this).loadAliases().isNotEmpty()
        if (!hasMailbox) return
        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }
}
