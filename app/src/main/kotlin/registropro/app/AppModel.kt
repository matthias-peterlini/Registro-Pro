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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import registropro.scanner.Anonymizer
import registropro.scanner.Teach
import registropro.scanner.RegisterMap
import registropro.scanner.Kind
import registropro.scanner.Item
import registropro.scanner.Capture
import registropro.scanner.Day
import registropro.scanner.Navigator
import registropro.scanner.Scanner
import java.time.LocalDate

sealed interface Screen {
    data object Welcome : Screen
    data class Browser(val url: String, val scan: Scan) : Screen
    data class Confirm(val found: Saved, val unread: Int) : Screen
    /** Cosa ha letto la guida, da confermare. */
    data class Check(val kind: Kind, val read: List<Item>, val found: Saved) : Screen
    data object Home : Screen
}

fun LocalDate.toDay() = Day(year, monthValue, dayOfMonth)

class AppModel(app: Application) : AndroidViewModel(app) {
    private val store = Store.get(app)
    val saved get() = store.saved
    var screen by mutableStateOf<Screen>(if (saved != null) Screen.Home else Screen.Welcome); private set
    var message by mutableStateOf<String?>(null)

    /** Cosa sta facendo la scansione; null se ferma. */
    var progress by mutableStateOf<String?>(null); private set
    /** Ultima scansione senza risultati: si può condividere la struttura anonima. */
    var failed by mutableStateOf(false); private set
    private var job: Job? = null
    /** La guida in corso, o null. */
    var guide by mutableStateOf<Guide?>(null)

    fun connect(input: String) {
        val url = Navigator.normalize(input) ?: run { message = "Non sembra un link valido. Copialo dal browser."; return }
        open(url)
    }

    private fun open(url: String) {
        stop(); failed = false; guide = null
        screen = Screen.Browser(url, Scan(notice = { message = it }, gone = {
            back()
            message = "La pagina del registro si è chiusa. Riaprila e riprova."
        }))
    }

    /** Aggiorna senza lasciare la schermata. */
    fun refresh() {
        val s = saved ?: return
        if (s.demo) return demo()
        if (s.problem == Problem.LOGIN) return login()
        viewModelScope.launch {
            Updates.run(getApplication())
            if (saved === s) message = "Il registro non risponde: riprova fra poco."
        }
    }

    /** All'apertura dell'app, se i dati hanno più di un quarto d'ora. */
    fun onOpen() {
        val s = saved ?: return
        if (s.demo) return
        Updates.schedule(getApplication())
        val old = System.currentTimeMillis() - s.updatedAt > 15 * 60_000
        if (screen == Screen.Home && old && s.problem != Problem.LOGIN) viewModelScope.launch { Updates.run(getApplication()) }
    }

    /** Serve lo studente: login scaduto, oppure il registro ha cambiato forma. */
    fun login() { saved?.let { open(it.startUrl) } }

    fun scan() { if (job?.isActive != true) job = viewModelScope.launch { run() } }
    fun stop() { job?.cancel(); job = null; progress = null }

    private suspend fun run() {
        val browser = screen as? Screen.Browser ?: return
        failed = false
        val known = saved?.takeIf { !it.demo && Navigator.hostOf(it.startUrl) == Navigator.hostOf(browser.url) }
        val result = browser.scan.run(known) { progress = it }
        progress = null
        if (screen !== browser) return
        when (result) {
            Scan.Result.NeedsLogin -> message = "Prima fai il login nel registro."
            Scan.Result.NotLoaded -> message = "La pagina non si è ancora caricata: riprova fra poco."
            Scan.Result.Nothing -> failed = true
            is Scan.Result.Done -> {
                val out = result.outcome
                if (known != null && known.items.any { it.isGrade } && out.items.none { it.isGrade }) {
                    failed = true; message = "Questa volta non trovo i voti: tengo quelli di prima."; return
                }
                val fresh = Saved(browser.url, out.map, out.items, out.pages, System.currentTimeMillis(), problem = Problem.PARTIAL.takeIf { out.unread > 0 })
                if (known != null && !out.relearned) { keep(fresh); message = "Aggiornato." } else screen = Screen.Confirm(fresh, out.unread)
            }
        }
    }

    /** Dall'app: riapre il registro e parte con la guida. */
    fun teach() { saved?.takeIf { !it.demo }?.let { open(it.startUrl); guide = Guide() } ?: run { message = "Con i dati inventati non serve: collega il tuo registro." } }

    /** La pagina con i campi indicati è arrivata: si impara la regola e si mostra cosa legge. */
    fun learned(kind: Kind, example: Capture) {
        val browser = screen as? Screen.Browser ?: return
        browser.scan.session.example = null
        val rule = Teach.learn(kind, example)
        val scanner = Scanner(LocalDate.now().toDay())
        val known = saved?.takeIf { !it.demo && Navigator.hostOf(it.startUrl) == Navigator.hostOf(browser.url) }
        val auto = known?.map ?: scanner.learn(browser.scan.session.captures)
        val map = auto.copy(taught = auto.taught.filter { it.kind != kind } + listOfNotNull(rule))
        val read = rule?.let { scanner.read(RegisterMap(rules = emptyList(), taught = listOf(it)), listOf(example)).items }.orEmpty()
        if (rule == null || read.isEmpty()) {
            message = "Con questo esempio non riesco a leggere: controlla la data e riprova."
            guide = Guide(kind)
            return
        }
        val others = known?.items ?: scanner.read(auto, browser.scan.session.captures).items
        val items = (others.filter { o -> o.kind != kind && read.none { it.date == o.date && it.text == o.text } } + read).sortedBy { it.date }
        val found = Saved(browser.url, map, items, (listOf(example.url) + known?.pages.orEmpty()).distinct(), System.currentTimeMillis(),
            sources = (known?.sources.orEmpty() + example.url).distinct())
        guide = null
        screen = Screen.Check(kind, read, found)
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
        open(s.startUrl)
        message = "Apri tu la pagina dei voti, poi tocca Scansiona."
    }

    private fun keep(s: Saved) {
        runCatching { store.save(s) }.onFailure { message = "Non riesco a salvare i dati sul telefono."; return }
        CookieManager.getInstance().flush() // così l'accesso resta valido anche se Android chiude l'app
        if (!s.demo) Updates.schedule(getApplication())
        screen = Screen.Home
    }

    fun back() { stop(); screen = if (saved != null) Screen.Home else Screen.Welcome }

    fun structure(): String = (screen as? Screen.Browser)?.let { Anonymizer.describe(it.scan.session.captures).take(90_000) }.orEmpty()

    fun disconnect() {
        stop(); store.clear()
        Updates.cancel(getApplication())
        CookieManager.getInstance().removeAllCookies(null)
        WebStorage.getInstance().deleteAllData()
        screen = Screen.Welcome
    }
}
