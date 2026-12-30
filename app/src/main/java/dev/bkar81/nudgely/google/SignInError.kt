package dev.bkar81.nudgely.google

// Nudgely · explains why Google sign-in failed, with Google's own code · © BYK. All Rights Reserved.
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import java.security.MessageDigest

class SignInProblem(val title: String, val code: String, val hint: List<String>, val sha1: String, val detail: String) {
    /** Text for "Copy details", to paste into a message or a note. */
    fun copyText() = "Nudgely sign-in problem\n$title\nGoogle code: $code\nApp: dev.bkar81.nudgely\nThis install's SHA-1: $sha1\n$detail"
}

object SignInError {
    /** The SHA-1 fingerprint of the key that signed this install. The Android OAuth client must have the same one. */
    fun sha1(ctx: Context): String = runCatching {
        val pm = ctx.packageManager
        val sigs = if (Build.VERSION.SDK_INT >= 28) {
            val i = pm.getPackageInfo(ctx.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            i.signingInfo?.let { if (it.hasMultipleSigners()) it.apkContentsSigners else it.signingCertificateHistory }
        } else @Suppress("DEPRECATION") pm.getPackageInfo(ctx.packageName, PackageManager.GET_SIGNATURES).signatures
        val d = MessageDigest.getInstance("SHA-1").digest(sigs!!.first().toByteArray())
        d.joinToString(":") { "%02X".format(it) }
    }.getOrDefault("unknown")

    fun explain(ctx: Context, e: Throwable?, cancelled: Boolean): SignInProblem {
        val api = e as? ApiException ?: e?.cause as? ApiException
        val code = api?.statusCode
        val name = code?.let { CommonStatusCodes.getStatusCodeString(it) }
        val codeTxt = if (code != null) "$name ($code)" else if (cancelled) "no answer (the Google window closed)" else (e?.javaClass?.simpleName ?: "unknown")
        val sha = sha1(ctx)
        val client = "In Google Cloud, open the project your PC version uses \u203a Clients \u203a make an Android client with package dev.bkar81.nudgely and this SHA-1: $sha"
        val test = "Under Google Auth Platform \u203a Audience \u203a Test users, add the Gmail you are signing in with."
        val (title, hint) = when (code) {
            CommonStatusCodes.DEVELOPER_ERROR -> "Google doesn\u2019t recognise this copy of Nudgely" to listOf(client,
                "If the client is there, check the SHA-1 matches exactly. A Play Store install needs a second client with the SHA-1 from Play Console \u203a App integrity.",
                "The Android client must be in the same project as the web client.")
            CommonStatusCodes.NETWORK_ERROR, CommonStatusCodes.TIMEOUT -> "Google couldn\u2019t be reached" to listOf("Check the internet and try again.")
            CommonStatusCodes.CANCELED, 12501 -> "The Google window closed before access was given" to listOf(
                "If you closed it yourself, press Connect again and allow every box.", client, test,
                "If Google said the app isn\u2019t verified, press Continue (or Advanced \u203a Go to Nudgely).")
            CommonStatusCodes.SIGN_IN_REQUIRED -> "Pick a Google account" to listOf("Press Connect again and pick your account.", test)
            CommonStatusCodes.INTERNAL_ERROR -> "Google had a problem" to listOf("Try again in a minute.", client, test)
            null -> (if (cancelled) "The Google window closed without an answer" else "Google sign-in failed") to listOf(
                "If you closed it yourself, press Connect again and allow every box.", client, test)
            else -> "Google sign-in failed" to listOf(client, test)
        }
        return SignInProblem(title, codeTxt, hint, sha, listOfNotNull(api?.status?.statusMessage, e?.message).distinct().joinToString(" \u00b7 "))
    }
}
