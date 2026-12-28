package io.github.lycheeappf.tmm.core.util

import io.github.lycheeappf.tmm.core.model.FakeAddress

/**
 * Formatierhilfen für Logzeilen (Logcat und [LogBuffer]): echte Rufnummern maskiert,
 * Nachrichtentexte nur als Länge. Fake-`+888…`-Adressen sind keine PII.
 */
object LogSafe {

    fun address(address: String): String {
        if (FakeAddress.isFakeAddress(address)) return address
        val digits = address.filter { it.isDigit() }
        return if (digits.length >= 4) "•••${digits.takeLast(4)}" else "•••"
    }

    fun textLength(text: String): String = "<len=${text.length}>"
}
