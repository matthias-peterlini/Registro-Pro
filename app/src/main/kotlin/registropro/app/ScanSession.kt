package registropro.app

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import registropro.scanner.Capture
import registropro.scanner.Field
import registropro.scanner.Item
import registropro.scanner.Kind
import registropro.scanner.Link
import registropro.scanner.Navigator
import registropro.scanner.RegisterMap
import registropro.scanner.Scanner

@Serializable
internal class BridgeLink(val href: String = "", val text: String = "")

@Serializable
internal class BridgeMessage(val type: String, val url: String = "", val body: String = "", val links: List<BridgeLink> = emptyList())

/** Pagine viste durante una scansione. Vivono solo in memoria e spariscono alla fine. */
class ScanSession {
    private class Seen(val page: String, val capture: Capture)

    private val seen = LinkedHashMap<String, Seen>()
    private val visited = mutableSetOf<String>()
    private val queue = ArrayDeque<Link>()
    val captures: List<Capture> get() = seen.values.map { it.capture }
    var needsLogin = false
        private set

    /** L'ultimo campo toccato durante la guida, con un contatore per distinguere due tocchi uguali. */
    var picked by mutableStateOf<Pair<Field, Int>?>(null)
        private set
    /** La pagina con i campi indicati dallo studente. */
    var example by mutableStateOf<Capture?>(null)

    /** I messaggi arrivano da una pagina web: dati non fidati, quindi formato e dimensioni si controllano. */
    fun onMessage(raw: String, page: String) {
        if (raw.length > 7_000_000) return
        val m = runCatching { json.decodeFromString<BridgeMessage>(raw) }.getOrNull() ?: return
        when (m.type) {
            "login" -> needsLogin = true
            "html" -> {
                add(page, Capture(m.url, "text/html", m.body))
                if (Navigator.siteOf(m.url) == Navigator.siteOf(page)) {
                    Navigator.usefulLinks(m.links.map { Link(it.href, it.text) }, page)
                        .filter { l -> l.href !in visited && queue.none { it.href == l.href } }.forEach(queue::addLast)
                }
            }
            "json" -> add(page, Capture(m.url, "application/json", m.body))
            "picked" -> picked = runCatching { Field.valueOf(m.body) }.getOrNull()?.let { it to (picked?.second ?: 0) + 1 }
            "example" -> example = Capture(m.url, "text/html", m.body)
        }
    }

    private fun add(page: String, c: Capture) {
        seen["${c.contentType}${c.body.hashCode()}:${c.body.length}"] = Seen(page, c)
        while (seen.size > 60 || seen.values.sumOf { it.capture.body.length } > 15_000_000) seen.remove(seen.keys.first())
    }

    fun pageStarted(url: String) { visited += url; needsLogin = false }

    fun enqueue(urls: List<String>) = urls.forEach { u -> if (u !in visited) queue.addFirst(Link(u, "")) }

    fun next(): Link? {
        if (visited.size > 14) return null
        while (true) {
            val l = queue.removeFirstOrNull() ?: return null
            if (l.href !in visited) return l
        }
    }

    class Outcome(val map: RegisterMap, val items: List<Item>, val pages: List<String>, val unread: Int, val relearned: Boolean, val sources: List<String> = emptyList())

    /** Usa la mappa già nota se funziona ancora, altrimenti ne impara una nuova. */
    fun finish(scanner: Scanner, known: RegisterMap?): Outcome {
        val all = captures
        var map = known ?: scanner.learn(all)
        var result = scanner.read(map, all)
        var relearned = known == null
        if (known != null && (result.items.isEmpty() || result.missing.isNotEmpty() || result.broken.isNotEmpty())) {
            val fresh = scanner.learn(all).copy(taught = known.taught)
            val again = scanner.read(fresh, all)
            if (again.items.size > result.items.size) { map = fresh; result = again; relearned = true }
        }
        val pages = seen.values.groupBy { it.page }.filter { (_, v) -> scanner.read(map, v.map { it.capture }).items.isNotEmpty() }.keys.toList()
        val sources = seen.values.filter { scanner.read(map, listOf(it.capture)).items.isNotEmpty() }.map { it.capture.url }.distinct()
        return Outcome(map, result.items, pages, result.unread, relearned, sources)
    }

    private companion object { val json = Json { ignoreUnknownKeys = true } }
}

val Item.isGrade get() = kind == Kind.GRADE
