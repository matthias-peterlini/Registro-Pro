package registropro.scanner

import com.fleeksoft.ksoup.Ksoup
import com.fleeksoft.ksoup.nodes.Element
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Una riga di dati, che arrivi da HTML o da JSON: campi con un nome strutturale. */
internal class Record(val fields: Map<String, String>, val element: Element? = null)

/** Record con la stessa forma. [locator] dice dove stanno e non contiene mai i loro valori. */
internal class Group(val locator: String, val topic: Topic?, val records: MutableList<Record> = mutableListOf())

/** Campi presi da intorno al record (titolo sopra, chiave del giorno...). */
internal const val CTX_DATE = "^date"
internal const val CTX_SUBJECT = "^subject"
internal const val CTX_HEADING = "^heading"

internal class Extractor(private val dates: Dates) {
    fun extract(c: Capture): List<Group> {
        val body = c.body.trimStart()
        return if ("json" in c.contentType || body.startsWith("{") || body.startsWith("[")) {
            runCatching { Json.parseToJsonElement(body) }.getOrNull()?.let { JsonWalk(c).run(it) }.orEmpty()
        } else HtmlWalk(c).run()
    }

    private fun urlTopic(url: String) = Topic.of(url.substringAfter("://").substringAfter('/', "").substringBefore('?'))

    private abstract class Collector {
        val groups = LinkedHashMap<String, Group>()
        fun add(locator: String, topic: Topic?, r: Record) {
            val key = "$locator@${topic ?: "-"}"
            groups.getOrPut(key) { Group(key, topic) }.records += r
        }
    }

    // ---- JSON ----

    private inner class JsonWalk(c: Capture) : Collector() {
        private val urlTopic = urlTopic(c.url)

        fun run(root: JsonElement): List<Group> { walk(root, "$", emptyMap(), null); return groups.values.toList() }

        private fun walk(e: JsonElement, path: String, ctx: Map<String, String>, topic: Topic?) {
            when (e) {
                is JsonArray -> e.forEach { child ->
                    if (child is JsonObject) {
                        val own = LinkedHashMap<String, String>().also { flatten(child, "", it) }
                        add("$path[]", topic ?: urlTopic, Record(ctx + own))
                    }
                    walk(child, "$path[]", ctx, topic)
                }
                is JsonObject -> {
                    val own = LinkedHashMap<String, String>().also { flatten(e, "", it) }
                    val inner = ctx + own.mapKeys { "^${it.key}" }
                    e.forEach { (k, v) ->
                        if (v is JsonPrimitive) return@forEach
                        if (isData(k)) walk(v, "$path.*", inner + keyContext(k), topic)
                        else walk(v, "$path.$k", inner, Topic.of(k) ?: topic)
                    }
                }
                else -> Unit
            }
        }

        private fun keyContext(k: String) = when {
            dates.whole(k) != null -> mapOf(CTX_DATE to k)
            Subjects.isKnown(k) -> mapOf(CTX_SUBJECT to k)
            else -> mapOf(CTX_HEADING to k)
        }

        private fun flatten(o: JsonObject, prefix: String, out: MutableMap<String, String>) {
            o.forEach { (k, v) ->
                val key = prefix + if (isData(k)) "*" else k
                when (v) {
                    is JsonNull -> Unit
                    is JsonPrimitive -> if (v.content.isNotBlank()) out[key] = clean(v.content)
                    is JsonObject -> flatten(v, "$key.", out)
                    is JsonArray -> Unit
                }
            }
        }
    }

    // ---- HTML ----

    private inner class HtmlWalk(private val c: Capture) : Collector() {
        private val headers = HashMap<Element, List<String>>()

        fun run(): List<Group> {
            val doc = Ksoup.parse(c.body)
            val pageTopic = Topic.of(doc.title()) ?: urlTopic(c.url)
            visit(doc.body(), "", pageTopic)
            return groups.values.toList()
        }

        private fun visit(e: Element, parentPath: String, pageTopic: Topic?) {
            if (e.tagName() in SKIP) return
            val path = if (parentPath.isEmpty()) signature(e) else "$parentPath>${signature(e)}"
            if (e.tagName() !in INLINE && e.tagName() != "body") record(e, path, pageTopic)
            e.children().forEach { visit(it, path, pageTopic) }
        }

        private fun record(e: Element, path: String, pageTopic: Topic?) {
            if (e.text().length !in 1..600) return
            val row = e.tagName() == "tr"
            val labels = if (row) labelsOf(e) else emptyList()
            if (row && e.children().none { it.tagName() == "td" }) return
            val fields = LinkedHashMap<String, String>()
            if (row) e.children().forEachIndexed { i, cell -> collect(cell, "$i:${labels.getOrElse(i) { "?" }}", fields) }
            else collect(e, "", fields)
            if (fields.isEmpty()) return
            val headings = context(e, fields)
            val topic = headings.firstNotNullOfOrNull { Topic.of(it) } ?: pageTopic
            add(if (row) "$path{${labels.joinToString("|")}}" else path, topic, Record(fields, e))
        }

        private fun collect(e: Element, key: String, out: MutableMap<String, String>) {
            val own = clean(e.ownText())
            if (own.isNotEmpty()) out[key.ifEmpty { "." }] = own
            for (a in listOf("title", "aria-label")) if (e.hasAttr(a)) clean(e.attr(a)).ifEmpty { null }?.let { out["$key@$a"] = it }
            val seen = HashMap<String, Int>()
            e.children().filter { it.tagName() !in SKIP }.forEach { child ->
                val s = signature(child)
                val n = seen.getOrElse(s) { 0 }
                seen[s] = n + 1
                collect(child, "$key/$s" + if (n > 0) "[$n]" else "", out)
            }
        }

        /** Titoli sopra al record, dal più vicino. Il primo che è una data o una materia diventa un campo. */
        private fun context(e: Element, fields: MutableMap<String, String>): List<String> {
            val headings = mutableListOf<String>()
            var at: Element? = e
            while (at != null && at.tagName() != "body") {
                val mine = signature(at)
                var prev = at.previousElementSibling()
                var steps = 0
                while (prev != null && steps++ < 300) {
                    if (signature(prev) != mine) {
                        val text = clean(prev.text())
                        val heading = prev.tagName() in HEADINGS
                        if (text.length in 1..60 && (heading || prev.children().isEmpty())) { // mai un riquadro intero
                            if (CTX_DATE !in fields && dates.whole(text) != null) fields[CTX_DATE] = text
                            else if (CTX_SUBJECT !in fields && Subjects.isKnown(text)) fields[CTX_SUBJECT] = text
                            if (heading) { headings += text; if (CTX_HEADING !in fields) fields[CTX_HEADING] = text }
                        }
                        if (heading) break // un titolo chiude la sezione
                    }
                    prev = prev.previousElementSibling()
                }
                at = at.parent()
            }
            return headings
        }

        private fun labelsOf(row: Element): List<String> {
            val table = generateSequence(row.parent()) { it.parent() }.firstOrNull { it.tagName() == "table" } ?: return emptyList()
            return headers.getOrPut(table) {
                table.select("tr").firstOrNull { it.children().size > 1 && it.children().all { c -> c.tagName() == "th" } }
                    ?.children()?.map { Labels.normalize(it.text()) }.orEmpty()
            }
        }
    }

    private companion object {
        val SKIP = setOf("script", "style", "noscript", "nav", "head", "svg", "select", "template")
        val INLINE = setOf("b", "i", "em", "strong", "small", "a", "br", "td", "th", "table", "tbody", "thead", "html")
        val HEADINGS = setOf("h1", "h2", "h3", "h4", "h5", "h6", "dt", "caption", "legend", "summary", "header")
        fun clean(s: String) = s.replace(Regex("[\\s\\u00a0]+"), " ").trim()
    }
}

/** Chiavi JSON che sono dati ("2026-12-03", "Matematica", un id) e non struttura. */
internal fun isData(k: String) =
    !Regex("[A-Za-z_][A-Za-z0-9_]{0,39}").matches(k) || Regex("\\d{3}").containsMatchIn(k) || Subjects.isKnown(k)

/** Intestazioni di colonna ricondotte a un vocabolario fisso; le altre diventano "?". */
internal object Labels {
    private val WORDS = listOf(
        "inserito" to "inserit|pubblicat|creat|assegnat", "scadenza" to "^per |scaden|consegn|entro", "data" to "data|giorno|date",
        "media" to "fa media|media", "materia" to "materia|disciplina|insegnamento", "voto" to "vot[oi]|valutazion|giudizio|esito",
        "tipo" to "tipo|tipologia|categoria", "peso" to "peso", "ora" to "^or[ae]", "docente" to "docente|prof",
        "testo" to "note|descrizion|comment|compit|dettagl|testo|argoment",
    ).map { (k, v) -> k to Regex(v) }

    fun normalize(s: String) = s.trim().lowercase().let { t -> WORDS.firstOrNull { it.second.containsMatchIn(t) }?.first ?: "?" }
}

/** Classi d'aspetto: cambiano da riga a riga (voto verde o rosso), quindi non dicono dove sta un dato. */
private val LOOK = Regex(
    "(?:(?:text|bg|is|color|colore)-?)?(?:green|red|blue|yellow|orange|gr[ea]y|black|white|purple|verde|ross[oa]|blu|giall[oa]|arancio(?:ne)?|grigi[oa]|ner[oa]|" +
        "success|danger|warning|info|muted|primary|secondary|odd|even|pari|dispari|first|last|active|attiv[oa]|selected|new|nuov[oa]|" +
        "positiv[oa]|negativ[oa]|insufficiente|sufficiente)",
)

/** Il nome strutturale di un elemento: tag e prima classe stabile. */
internal fun signature(e: Element): String {
    // Solo la prima classe "stabile": quelle con molte cifre cambiano a ogni pubblicazione o contengono id.
    if (e.tagName() == "tr" || e.tagName() == "td") return e.tagName()
    val cls = e.classNames().firstOrNull { it.length in 1..30 && !Regex("\\d{3}").containsMatchIn(it) && !LOOK.matches(it.lowercase()) }
    return e.tagName() + if (cls != null) ".$cls" else ""
}
