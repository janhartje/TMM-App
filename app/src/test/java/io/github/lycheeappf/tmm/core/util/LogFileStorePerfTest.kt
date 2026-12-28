package io.github.lycheeappf.tmm.core.util

import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * Mikrobenchmark für den Schreibpfad von [LogFileStore]. Läuft nur, wenn die
 * Umgebungsvariable `TMM_PERF_OUT` auf ein Ausgabeverzeichnis zeigt; Ergebnisse
 * gelten für die JVM, nicht für Geräte. Synthetische Einträge, kein Nutzerinhalt.
 */
class LogFileStorePerfTest {

    @get:Rule val tmp = TemporaryFolder()

    private val entries = (0 until ENTRIES).map {
        LogBuffer.LogEntry(it.toLong(), LogBuffer.Level.Info, "PerfTag", "synthetic log message number $it with some padding text")
    }

    private fun measure(write: (LogFileStore) -> Unit): Long {
        val store = LogFileStore(File(tmp.newFolder(), "diagnostics"), UnconfinedTestDispatcher())
        val start = System.nanoTime()
        write(store)
        val elapsed = (System.nanoTime() - start) / 1_000_000
        store.close()
        return elapsed
    }

    @Test fun `write path timing`() {
        val out = System.getenv("TMM_PERF_OUT")
        assumeTrue(out != null)
        val modes = mapOf<String, (LogFileStore) -> Unit>(
            "per-entry" to { s -> entries.forEach { s.writeEntry(it) } },
            "batched-64" to { s -> entries.chunked(64).forEach { s.writeEntries(it) } }
        )
        val lines = mutableListOf("mode,run_ms")
        for ((name, mode) in modes) {
            repeat(WARMUP) { measure(mode) }
            repeat(RUNS) { lines += "$name,${measure(mode)}" }
        }
        File(out!!).apply { mkdirs() }
        File(out, "logfilestore-${System.getenv("TMM_PERF_LABEL") ?: "run"}.csv").writeText(lines.joinToString("\n") + "\n")
    }

    private companion object {
        const val ENTRIES = 10_000
        const val WARMUP = 3
        const val RUNS = 10
    }
}
