package registropro.scanner

import com.fleeksoft.ksoup.Ksoup
import com.fleeksoft.ksoup.nodes.Element
import com.fleeksoft.ksoup.nodes.TextNode
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * La forma di una pagina senza il contenuto, per capire perché un registro non si legge.
 * Le lettere diventano "a", le cifre "9"; restano leggibili solo le intestazioni del vocabolario fisso.
 */
object Anonymizer {
    fun describe(captures: List<Capture>): String = captures.joinToString("\n\n") { c ->
        val host = Navigator.hostOf(c.url) ?: "?"
        "### $host\n" + if ("json" in c.contentType) runCatching { json(Json.parseToJsonElement(c.body)) }.getOrElse { "(json illeggibile)" }
        else buildString { html(Ksoup.parse(c.body).body(), 0, this) }
    }

    internal fun mask(s: String) = s.trim().replace(Regex("\\s+"), " ").take(80).map {
        when { it.isDigit() -> '9'; it.isLetter() -> if (it.isUpperCase()) 'A' else 'a'; else -> it }
    }.joinToString("")

    private fun json(e: JsonElement): String = when (e) {
        is JsonNull -> "null"
        is JsonPrimitive -> if (e.isString) "\"${mask(e.content).replace("\"", "'")}\"" else mask(e.content)
        is JsonArray -> e.take(3).joinToString(",", "[", if (e.size > 3) ",…]" else "]") { json(it) }
        is JsonObject -> e.entries.joinToString(",", "{", "}") { (k, v) -> "\"${if (isData(k)) mask(k) else k}\":${json(v)}" }
    }

    private fun html(e: Element, depth: Int, out: StringBuilder) {
        if (e.tagName() in setOf("script", "style", "svg", "noscript") || out.length > 60_000) return
        val pad = " ".repeat(depth)
        out.append(pad).append('<').append(e.tagName())
        val classes = e.classNames().filter { it.length <= 30 && !Regex("\\d{3}").containsMatchIn(it) }
        if (classes.isNotEmpty()) out.append(" class=").append(classes.joinToString("."))
        out.append("> ")
        val text = e.childNodes().filterIsInstance<TextNode>().joinToString(" ") { it.text() }.trim()
        val label = if (e.tagName() == "th") Labels.normalize(text).takeIf { it != "?" }?.let { "[$it]" } else null
        out.append(label ?: mask(text)).append('\n')
        // Tre righe uguali bastano per capire la forma.
        var last = ""
        var run = 0
        for (child in e.children()) {
            val sig = child.tagName() + child.className()
            run = if (sig == last) run + 1 else 1
            last = sig
            if (run <= 3) html(child, depth + 1, out)
        }
    }
}
