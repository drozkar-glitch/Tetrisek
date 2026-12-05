package cz.mares.tetrisek.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CreatePasswordRequest
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetPasswordOption
import androidx.credentials.PasswordCredential

private fun Context.findActivity(): Activity? {
    var ctx: Context? = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

@Composable
actual fun rememberCredentialBridge(): CredentialBridge {
    val context = LocalContext.current
    return remember(context) {
        object : CredentialBridge {
            override val isSupported: Boolean
                get() = context.findActivity() != null

            override suspend fun saveCredentials(username: String, secret: String) {
                val activity = context.findActivity() ?: return
                if (username.isBlank() || secret.isBlank()) return
                try {
                    val manager = CredentialManager.create(activity)
                    val request = CreatePasswordRequest(
                        id = username.trim(),
                        password = secret.trim()
                    )
                    manager.createCredential(activity, request)
                } catch (_: Throwable) {
                }
            }

            override suspend fun loadCredentials(): Pair<String, String>? {
                val activity = context.findActivity() ?: return null
                return try {
                    val manager = CredentialManager.create(activity)
                    val request = GetCredentialRequest(listOf(GetPasswordOption()))
                    val response = manager.getCredential(activity, request)
                    val cred = response.credential
                    if (cred is PasswordCredential) {
                        cred.id to cred.password
                    } else {
                        null
                    }
                } catch (_: Throwable) {
                    null
                }
            }
        }
    }
}
