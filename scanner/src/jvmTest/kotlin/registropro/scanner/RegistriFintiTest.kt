package registropro.scanner

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Misura lo scanner: impara sullo studente "a", poi riusa la stessa mappa sullo studente "b". */
class RegistriFintiTest {
    @Serializable private class Page(val url: String, val contentType: String, val file: String)
    @Serializable private data class Truth(
        val kind: Kind, val subject: String?, val date: String, val text: String,
        val raw: String? = null, val value: Double? = null, val counts: Boolean = true,
    )

    private class Score(val expected: Int, val found: Int, val right: Int, val errors: List<String>)

    private val scanner = Scanner(Day(2026, 12, 1))
    private fun file(path: String) = checkNotNull(javaClass.getResource("/registri/$path")) { path }.readText()
    private fun pages(dir: String) = Json.decodeFromString<List<Page>>(file("$dir/pagine.json")).map { Capture(it.url, it.contentType, file("$dir/${it.file}")) }
    private fun truth(dir: String) = Json.decodeFromString<List<Truth>>(file("$dir/verita.json"))

    /** Un dato è giusto solo se lo sono TUTTI i campi, testo compreso. */
    private fun score(items: List<Item>, truth: List<Truth>): Score {
        fun key(t: Truth) = listOf(t.kind, t.subject?.lowercase(), t.date, t.raw, t.value, t.counts, t.text)
        val left = truth.map(::key).toMutableList()
        val extra = items.map { listOf(it.kind, it.subject?.lowercase(), it.date.toString(), it.gradeRaw, it.gradeValue, it.countsForAverage, it.text) }
            .filterNot { left.remove(it) }
        return Score(truth.size, items.size, items.size - extra.size, extra.map { "  letto male o di troppo: $it" } + left.map { "  mancante: $it" })
    }

    private fun check(register: String) {
        val map = scanner.learn(pages("$register/a"))
        val stored = Json.encodeToString(map)
        println("\n== $register: ${map.rules.size} regole")
        map.rules.forEach { println("   $it") }
        val scores = listOf("a", "b").map { who ->
            val result = scanner.read(Json.decodeFromString(stored), pages("$register/$who"))
            score(result.items, truth("$register/$who")).also { s ->
                println("   studente $who: attesi ${s.expected}, letti ${s.found}, giusti ${s.right}, da confermare ${result.items.count { it.needsCheck }}, righe non lette ${result.unread}")
                s.errors.forEach(::println)
            }
        }
        for (who in listOf("a", "b")) for (t in truth("$register/$who")) {
            assertFalse(t.text.length > 3 && t.text in stored, "la mappa contiene un testo dello studente: ${t.text}")
            assertFalse(t.subject != null && t.subject.lowercase() in stored.lowercase(), "la mappa contiene una materia: ${t.subject}")
        }
        for (name in listOf("Giulia", "Finti", "Omar", "Inventato")) assertFalse(name in stored)
        scores.forEach { assertEquals(it.expected to it.expected, it.found to it.right, it.errors.joinToString("\n")) }
    }

    @Test fun tabelle() = check("tabelle")
    @Test fun api() = check("api")
    @Test fun disordinato() = check("disordinato")
    @Test fun sorpresa() = check("sorpresa")

    @Test fun unVotoIllegibileNonSparisceInSilenzio() {
        val map = scanner.learn(pages("tabelle/a"))
        val odd = pages("tabelle/a").map { Capture(it.url, it.contentType, it.body.replace("<td>6½</td>", "<td>§</td>")) }
        assertEquals(1, scanner.read(map, odd).unread)
    }

    @Test fun leMaterieFuoriVocabolarioSiLeggono() {
        for (register in listOf("tabelle", "api", "disordinato", "sorpresa")) {
            val map = scanner.learn(pages("$register/a"))
            val renamed = pages("$register/b").map { Capture(it.url, it.contentType, it.body.replace(Regex("(?i)religione"), "Enologia")) }
            val subjects = scanner.read(map, renamed).items.map { it.subject }
            assertTrue("Enologia" in subjects, "$register: $subjects")
        }
    }

    @Test fun seIlRegistroCambiaFormaLoDice() {
        val map = scanner.learn(pages("tabelle/a"))
        val changed = pages("tabelle/a").map { Capture(it.url, it.contentType, it.body.replace("griglia", "nuova")) }
        val result = scanner.read(map, changed)
        assertTrue(result.items.isEmpty())
        assertEquals(map.rules, result.missing)
    }
}
