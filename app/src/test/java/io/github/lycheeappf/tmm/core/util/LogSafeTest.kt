package io.github.lycheeappf.tmm.core.util

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.io.File

class LogSafeTest {

    @Test fun `echte Rufnummer wird auf die letzten vier Ziffern maskiert`() {
        assertThat(LogSafe.address("+49 151 5550123")).isEqualTo("•••0123")
    }

    @Test fun `kurze oder leere Adresse verraet keine Ziffern`() {
        assertThat(LogSafe.address("123")).isEqualTo("•••")
        assertThat(LogSafe.address("")).isEqualTo("•••")
    }

    @Test fun `Fake-Adresse bleibt zur Diagnose sichtbar`() {
        assertThat(LogSafe.address("+888100000000")).isEqualTo("+888100000000")
    }

    @Test fun `Textinhalt wird nur als Laenge ausgegeben`() {
        val summary = LogSafe.textLength("Geheimer Diktattext")
        assertThat(summary).isEqualTo("<len=19>")
        assertThat(summary).doesNotContain("Geheimer")
    }

    @Test fun `Produktionscode loggt keine Nachrichtentexte oder Kontaktnamen in Logcat`() {
        val forbidden = listOf(
            Regex("""Log\.\w\(.*body=[$]\w"""),
            Regex("""Log\.\w\(.*[$]displayName"""),
            Regex("""Log\.\w\(.*from [$]address"""),
            Regex("""Log\.\w\(.*[$]data\b"""),
            Regex("""lost reply for""")
        )
        val offenders = File("src/main/java").walkTopDown().filter { it.extension == "kt" }
            .flatMap { f ->
                f.readLines().withIndex().filter { (_, line) -> forbidden.any { it.containsMatchIn(line) } }
                    .map { "${f.name}:${it.index + 1}" }
            }.toList()
        assertThat(offenders).isEmpty()
    }
}
