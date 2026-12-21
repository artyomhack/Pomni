package com.pomni.app.ui

import android.content.Context
import android.os.Build

/** Строка версии приложения для экрана «О приложении» и письма обратной связи. */
fun appVersionLabel(context: Context): String {
    val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
    val name = packageInfo.versionName ?: "1.3"
    val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        packageInfo.longVersionCode
    } else {
        @Suppress("DEPRECATION")
        packageInfo.versionCode.toLong()
    }
    return "$name ($code)"
}
