package registropro.app

import android.app.Application
import android.webkit.CookieManager
import android.webkit.WebStorage
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import registropro.scanner.Anonymizer
import registropro.scanner.Day
import registropro.scanner.Navigator
import registropro.scanner.Scanner
import java.time.LocalDate

sealed interface Screen {
    data object Welcome : Screen
    data class Browser(val url: String, val refresh: Boolean) : Screen
    data class Confirm(val found: Saved, val unread: Int) : Screen
    data object Home : Screen
}

fun LocalDate.toDay() = Day(year, monthValue, dayOfMonth)

class AppModel(app: Application) : AndroidViewModel(app) {
    private val store = Store(app)
    var saved by mutableStateOf(store.load()); private set
    var screen by mutableStateOf<Screen>(if (saved != null) Screen.Home else Screen.Welcome); private set
    var message by mutableStateOf<String?>(null)

    /** Cosa sta facendo la scansione; null se ferma. */
    var progress by mutableStateOf<String?>(null); private set
    /** Ultima scansione senza risultati: si può condividere la struttura anonima. */
    var failed by mutableStateOf(false); private set
    var load by mutableStateOf<((String) -> Unit)?>(null)

    /** La pagina sta ancora arrivando: con poca rete può volerci molto più di un paio di secondi. */
    var loading = false; private set
    private var session = ScanSession()
    private var lastActivity = 0L
    private var job: Job? = null

    fun connect(input: String) {
        val url = Navigator.normalize(input) ?: run { message = "Non sembra un link valido. Copialo dal browser."; return }
        open(url, refresh = false)
    }

    private fun open(url: String, refresh: Boolean) {
        stop(); session = ScanSession(); failed = false; loading = true
        screen = Screen.Browser(url, refresh)
    }

    fun refresh() {
        val s = saved ?: return
        if (s.demo) return demo()
        open(s.startUrl, refresh = true)
        // Se la sessione è ancora valida parte da sola; se compare il login aspetta lo studente.
        job = viewModelScope.launch {
            progress = "Apro il registro…"
            settle()
            if (session.needsLogin || session.captures.isEmpty()) { progress = null; message = "Rifai il login, poi tocca Scansiona." } else run()
        }
    }

    fun onMessage(raw: String, page: String) { lastActivity = now(); session.onMessage(raw, page) }
    fun onPage(url: String) { loading = true; lastActivity = now(); session.pageStarted(url) }
    fun onPageDone() { loading = false; lastActivity = now() }

    private fun go(url: String): Boolean {
        val open = load ?: return false
        loading = true
        open(url)
        return true
    }

    fun scan() { if (job?.isActive != true) job = viewModelScope.launch { run() } }
    fun stop() { job?.cancel(); job = null; progress = null }

    /** Aspetta la pagina (un minuto al massimo) e poi 2 secondi senza nuovi dati (altri 15 al massimo). */
    private suspend fun settle() {
        val asked = now()
        while (loading && now() - asked < 60_000) delay(200)
        val start = now(); lastActivity = start
        while (now() - start < 15_000 && now() - lastActivity < 2_000) delay(200)
    }

    private suspend fun run() {
        failed = false
        progress = "Guardo questa pagina…"
        settle()
        if (session.needsLogin) { message = "Prima fai il login nel registro."; progress = null; return }
        if (session.captures.isEmpty()) { message = "La pagina non si è ancora caricata: riprova fra poco."; progress = null; return }
        val s = session
        val url = (screen as? Screen.Browser)?.url ?: return
        val known = saved?.takeIf { !it.demo && Navigator.hostOf(it.startUrl) == Navigator.hostOf(url) }
        known?.let { s.enqueue(it.pages) }
        while (true) {
            val link = s.next() ?: break
            progress = if (link.text.isBlank()) "Controllo le tue pagine…" else "Apro “${link.text}”…"
            if (!go(link.href)) break
            settle()
            if (s.needsLogin) { progress = null; message = "La sessione è scaduta: rifai il login e riprova."; return }
        }
        progress = "Metto in ordine…"
        val today = LocalDate.now().toDay()
        val out = withContext(Dispatchers.Default) { s.finish(Scanner(today), known?.map) }
        progress = null
        if (out.items.isEmpty()) { failed = true; return }
        val lostGrades = known != null && known.items.any { it.isGrade } && out.items.none { it.isGrade }
        if (lostGrades) { failed = true; message = "Questa volta non trovo i voti: tengo quelli di prima."; return }
        val result = Saved(url, out.map, out.items, out.pages, System.currentTimeMillis())
        if (known != null && !out.relearned) { keep(result); message = if (out.unread > 0) "Aggiornato, ma alcune righe non si leggono: controlla sul registro." else "Aggiornato." }
        else screen = Screen.Confirm(result, out.unread)
    }

    fun demo() {
        stop()
        val today = LocalDate.now()
        viewModelScope.launch {
            val s = withContext(Dispatchers.Default) {
                val scanner = Scanner(today.toDay()); val pages = listOf(Demo.page(today)); val map = scanner.learn(pages)
                Saved(Demo.URL, map, scanner.read(map, pages).items, updatedAt = System.currentTimeMillis(), demo = true)
            }
            if (saved?.demo == true) keep(s) else screen = Screen.Confirm(s, 0)
        }
    }

    fun confirm(s: Saved) = keep(s)

    /** I dati non tornano: si torna al registro per aprire a mano la pagina giusta. */
    fun reject(s: Saved) {
        if (s.demo) { screen = Screen.Welcome; return }
        open(s.startUrl, refresh = false)
        message = "Apri tu la pagina dei voti, poi tocca Scansiona."
    }

    private fun keep(s: Saved) {
        if (!s.demo) runCatching { store.save(s) }.onFailure { message = "Non riesco a salvare i dati sul telefono." }
        saved = s; screen = Screen.Home; session = ScanSession()
    }

    fun back() { stop(); session = ScanSession(); screen = if (saved != null) Screen.Home else Screen.Welcome }

    fun structure(): String = Anonymizer.describe(session.captures).take(90_000)

    fun disconnect() {
        store.clear(); saved = null; stop()
        CookieManager.getInstance().removeAllCookies(null)
        WebStorage.getInstance().deleteAllData()
        screen = Screen.Welcome
    }

    private fun now() = android.os.SystemClock.elapsedRealtime()
}
