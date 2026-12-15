package com.arkhins.akashic.keystore

import java.util.Locale

actual fun countryName(code: String): String? {
    if (code.length != 2 || !code.all(Char::isLetter)) return null
    val name = Locale("", code.uppercase()).getDisplayCountry(Locale.ENGLISH)
    return name.takeIf { it.isNotBlank() && !it.equals(code, ignoreCase = true) }
}
