package com.pomni.app.ui

import android.content.Context

/** Строка версии приложения для экрана «О приложении» и письма обратной связи. */
fun appVersionLabel(context: Context): String {
    val packageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
    return packageInfo.versionName ?: "1.4"
}
