package registropro.app

import android.os.SystemClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import registropro.scanner.Link
import registropro.scanner.RegisterMap
import registropro.scanner.Scanner
import java.time.LocalDate

/**
 * Una visita al registro, con lo schermo aperto o in background.
 * Riceve gli eventi della WebView e decide quali pagine aprire.
 */
class Scan(private val notice: (String) -> Unit = {}, private val gone: () -> Unit = {}) {
    val session = ScanSession()
    var load: ((String) -> Unit)? = null

    /** La pagina sta ancora arrivando: con poca rete può volerci molto più di un paio di secondi. */
    var loading = true
        private set
    private var closed = false
    private var lastActivity = 0L

    fun onMessage(raw: String, page: String) { lastActivity = now(); session.onMessage(raw, page) }
    fun onPage(url: String) { loading = true; lastActivity = now(); session.pageStarted(url) }
    fun onPageDone() { loading = false; lastActivity = now() }
    fun onNotice(text: String) = notice(text)
    fun onClosed() { closed = true; loading = false; gone() }

    sealed interface Result {
        data object NeedsLogin : Result
        data object NotLoaded : Result
        data object Nothing : Result
        class Done(val outcome: ScanSession.Outcome) : Result
    }

    private fun go(url: String): Boolean {
        val open = load ?: return false
        if (closed) return false
        loading = true
        open(url)
        return true
    }

    /** Aspetta la pagina (un minuto al massimo) e poi 2 secondi senza nuovi dati (altri 15 al massimo). */
    private suspend fun settle() {
        val asked = now()
        while (loading && now() - asked < 60_000) delay(200)
        val start = now()
        lastActivity = start
        while (!closed && now() - start < 15_000 && now() - lastActivity < 2_000) delay(200)
    }

    /** Legge la pagina aperta, poi le pagine già note e quelle che sembrano utili. */
    suspend fun run(known: Saved?, progress: (String) -> Unit = {}): Result {
        progress("Guardo questa pagina…")
        settle()
        if (session.needsLogin) return Result.NeedsLogin
        if (session.captures.isEmpty()) return Result.NotLoaded
        known?.let { session.enqueue(it.pages) }
        while (true) {
            val link: Link = session.next() ?: break
            progress(if (link.text.isBlank()) "Controllo le tue pagine…" else "Apro “${link.text}”…")
            if (!go(link.href)) break
            settle()
            if (session.needsLogin) return Result.NeedsLogin
        }
        progress("Metto in ordine…")
        val map: RegisterMap? = known?.map
        val out = withContext(Dispatchers.Default) { session.finish(Scanner(LocalDate.now().toDay()), map) }
        return if (out.items.isEmpty()) Result.Nothing else Result.Done(out)
    }

    private fun now() = SystemClock.elapsedRealtime()
}
