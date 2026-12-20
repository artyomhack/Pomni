package com.pomni.app.ui.personalization

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.pomni.app.R

/**
 * Открывает письмо с отзывом через Gmail (если установлен), иначе — стандартный выбор
 * почтового приложения. Версия приложения и данные устройства подставляются в тело письма.
 */
fun sendFeedbackEmail(context: Context, appVersion: String): Boolean {
    val subject = context.getString(R.string.feedback_email_subject)
    val body = context.getString(
        R.string.feedback_email_body,
        appVersion,
        Build.MANUFACTURER,
        Build.MODEL,
        Build.VERSION.RELEASE,
    )
    val recipient = context.getString(R.string.feedback_email_address).trim()
    val uri = if (recipient.isEmpty()) Uri.parse("mailto:") else Uri.parse("mailto:$recipient")
    val intent = Intent(Intent.ACTION_SENDTO, uri).apply {
        putExtra(Intent.EXTRA_SUBJECT, subject)
        putExtra(Intent.EXTRA_TEXT, body)
    }
    val gmailIntent = Intent(intent).setPackage(GMAIL_PACKAGE)
    return try {
        context.startActivity(gmailIntent)
        true
    } catch (_: ActivityNotFoundException) {
        try {
            context.startActivity(
                Intent.createChooser(intent, context.getString(R.string.feedback_email_chooser)),
            )
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
    }
}

private const val GMAIL_PACKAGE = "com.google.android.gm"
