package com.tombad.tempmail.data

import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.GoogleAuthUtil
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInAccount
import com.google.android.gms.auth.api.signin.GoogleSignInClient
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object GmailAuth {
    const val SCOPE_READONLY = "https://www.googleapis.com/auth/gmail.readonly"
    const val SCOPE_SETTINGS = "https://www.googleapis.com/auth/gmail.settings.basic"
    private const val TOKEN_SCOPE = "oauth2:$SCOPE_READONLY $SCOPE_SETTINGS"

    fun signInClient(context: Context): GoogleSignInClient {
        val options =
            GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
                .requestScopes(Scope(SCOPE_READONLY), Scope(SCOPE_SETTINGS))
                .requestEmail()
                .build()
        return GoogleSignIn.getClient(context, options)
    }

    fun signInIntent(context: Context): Intent = signInClient(context).signInIntent

    fun lastSignedInAccount(context: Context): GoogleSignInAccount? = GoogleSignIn.getLastSignedInAccount(context)

    suspend fun accessToken(
        context: Context,
        account: GoogleSignInAccount,
    ): String =
        withContext(Dispatchers.IO) {
            val googleAccount =
                account.account ?: throw IllegalStateException("No Google account")
            GoogleAuthUtil.getToken(context, googleAccount, TOKEN_SCOPE)
        }

    fun invalidateToken(
        context: Context,
        token: String,
    ) {
        try {
            GoogleAuthUtil.clearToken(context, token)
        } catch (e: Exception) {
            // Best effort; a stale token just fails the next call.
        }
    }

    fun signOut(
        context: Context,
        onDone: () -> Unit,
    ) {
        signInClient(context).signOut().addOnCompleteListener { onDone() }
    }
}
