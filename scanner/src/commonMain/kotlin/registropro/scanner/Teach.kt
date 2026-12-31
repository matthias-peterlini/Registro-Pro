package registropro.scanner

import com.fleeksoft.ksoup.Ksoup
import com.fleeksoft.ksoup.nodes.Element
import kotlinx.serialization.Serializable

/** Quello che lo studente può indicare toccando la pagina. */
enum class Field { TEXT, GRADE, SUBJECT, DATE, TEACHER }

/** Dove sta un campo: dentro la riga ([path]), oppure in un titolo sopra ([above]). */
@Serializable
data class Spot(val path: List<String>, val above: Boolean = false)

/** Una regola insegnata a mano. Come le altre contiene solo struttura, mai quello che c'è scritto. */
@Serializable
data class Taught(val kind: Kind, val page: String, val row: String, val fields: Map<Field, Spot>)

/**
 * Impara da un esempio indicato dallo studente. Nella pagina gli elementi toccati
 * hanno l'attributo `data-rp` con il nome del campo.
 */
object Teach {
    const val MARK = "data-rp"

    /** Null se l'esempio non basta: manca il testo (o il voto), o il campo non è più nella pagina. */
    fun learn(kind: Kind, page: Capture): Taught? {
        val body = Ksoup.parse(page.body).body()
        val marks = Field.entries.mapNotNull { f -> body.selectFirst("[$MARK=${f.name}]")?.let { f to it } }.toMap()
        val anchor = marks[if (kind == Kind.GRADE) Field.GRADE else Field.TEXT] ?: return null

        // La riga è il blocco più piccolo che tiene più campi possibile, senza diventare un elenco di righe.
        var best = anchor
        var bestCount = 0
        var at: Element? = anchor
        while (at != null && at !== body) {
            if (at !== anchor && follow(at, steps(at, anchor).map { it.substringBefore('#') }).size > 1) break
            val inside = marks.values.count { within(it, at!!) }
            if (inside > bestCount) { best = at; bestCount = inside }
            at = at.parent()
        }
        // In una tabella la riga è sempre il <tr>, anche se tutti i campi toccati stanno in una cella.
        generateSequence(best) { it.parent() }.firstOrNull { it.tagName() == "tr" }?.let { best = it }

        val fields = marks.mapValues { (_, e) -> if (within(e, best)) Spot(steps(best, e)) else Spot(listOf(signature(e)), above = true) }
        return Taught(kind, pageKey(page.url), path(best), fields)
    }

    internal fun read(rule: Taught, page: Capture, dates: Dates): List<Item> {
        if ("html" !in page.contentType || pageKey(page.url) != rule.page) return emptyList()
        val body = Ksoup.parse(page.body).body()
        return body.getAllElements().filter { it !== body && path(it) == rule.row }.mapNotNull { row ->
            fun value(f: Field): String? {
                val spot = rule.fields[f] ?: return null
                val found = if (spot.above) above(row, spot.path.single()) else follow(row, spot.path).firstOrNull()
                return found?.text()?.replace(Regex("[\\s\\u00a0]+"), " ")?.trim()?.ifEmpty { null }
            }
            val date = value(Field.DATE)?.let { dates.whole(it) ?: dates.find(it)?.value } ?: return@mapNotNull null
            val subject = value(Field.SUBJECT)?.trimEnd(':', ' ', '-')
            val teacher = value(Field.TEACHER)
            val text = value(Field.TEXT).orEmpty()
            if (rule.kind == Kind.GRADE) {
                val grade = value(Field.GRADE)?.let { Grades.parse(it) ?: Grades.inside(it) } ?: return@mapNotNull null
                Item(Kind.GRADE, subject, date, text, grade.raw, grade.value, grade.value != null, if (grade.sure) 0.9 else 0.5, teacher)
            } else {
                if (text.isEmpty()) return@mapNotNull null
                val kind = if (rule.kind == Kind.HOMEWORK && Kinds.ofText(text) == Kind.TEST) Kind.TEST else rule.kind
                Item(kind, subject, date, text, confidence = 0.9, teacher = teacher)
            }
        }
    }

    /** La pagina senza parametri né numeri, che spesso cambiano a ogni accesso. */
    internal fun pageKey(url: String): String {
        val hash = url.substringAfter('#', "").substringBefore('?')
        return (url.substringBefore('#').substringBefore('?') + "#" + hash).replace(Regex("\\d+"), "0")
    }

    private fun within(e: Element, outer: Element) = generateSequence(e) { it.parent() }.any { it === outer }

    private fun path(e: Element): String =
        generateSequence(e) { it.parent() }.takeWhile { it.tagName() != "body" }.map(::signature).toList().asReversed().joinToString(">")

    /** I passi da [outer] a [e], come "div.testo#0": il numero conta solo i fratelli uguali. */
    private fun steps(outer: Element, e: Element): List<String> =
        generateSequence(e) { it.parent() }.takeWhile { it !== outer }.map { c ->
            val s = signature(c)
            "$s#${c.parent()?.children()?.filter { signature(it) == s }?.indexOfFirst { it === c } ?: 0}"
        }.toList().asReversed()

    /** Segue i passi; senza "#n" prende tutti i fratelli uguali. */
    private fun follow(from: Element, steps: List<String>): List<Element> = steps.fold(listOf(from)) { at, step ->
        val s = step.substringBefore('#')
        val n = step.substringAfter('#', "").toIntOrNull()
        at.flatMap { e ->
            val same = e.children().filter { signature(it) == s }
            if (n == null) same else listOfNotNull(same.getOrNull(n))
        }
    }

    /** Il titolo più vicino sopra la riga con quella forma. */
    private fun above(row: Element, sig: String): Element? {
        var at: Element? = row
        while (at != null && at.tagName() != "body") {
            var prev = at.previousElementSibling()
            while (prev != null) {
                prev.getAllElements().lastOrNull { signature(it) == sig }?.let { return it }
                prev = prev.previousElementSibling()
            }
            at = at.parent()
        }
        return null
    }
}
