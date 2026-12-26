package com.pomni.app.ui

import java.util.Locale

/** Делает первую букву заглавной; используется при вводе в пустое поле. */
fun capitalizeFirstLetter(text: String): String {
    if (text.isEmpty()) return text
    val first = text[0]
    if (!first.isLowerCase()) return text
    return text.replaceFirstChar { it.titlecase(Locale.getDefault()) }
}
