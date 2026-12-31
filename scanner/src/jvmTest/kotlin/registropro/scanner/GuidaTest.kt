package registropro.scanner

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** La guida a tocchi: da un solo esempio indicato si leggono tutte le righe simili. */
class GuidaTest {
    private val scanner = Scanner(Day(2026, 12, 1))

    /** Una disposizione strana: data in un titolo sopra, prof e materia in blocchetti. */
    private fun page(days: List<Pair<String, List<List<String>>>>, mark: Boolean): Capture {
        var first = mark
        val body = days.joinToString("") { (day, rows) ->
            "<div class='giorno'><div class='quando'>$day</div>" + rows.joinToString("") { (m, p, t) ->
                fun a(f: String) = if (first) " data-rp='$f'" else ""
                val row = "<div class='riquadro'><span class='m'${a("SUBJECT")}>$m</span><span class='p'${a("TEACHER")}>$p</span><p${a("TEXT")}>$t</p></div>"
                first = false
                row
            } + "</div>"
        }.let { if (mark) it.replaceFirst("<div class='quando'>", "<div class='quando' data-rp='DATE'>") else it }
        return Capture("https://r.example/u/123/compiti?t=abc", "text/html", "<main>$body</main>")
    }

    private val one = listOf("03/12/2026" to listOf(listOf("Latino", "Bianchi", "Versione 4"), listOf("Fisica", "Verdi", "Verifica sul moto")))
    private val other = listOf("09/12/2026" to listOf(listOf("Arte", "Neri", "Disegno")), "10/12/2026" to listOf(listOf("Latino", "Bianchi", "Declinazioni"), listOf("Storia", "Rossi", "Pagina 40")))

    @Test fun daUnEsempioLeggeTutto() {
        val rule = assertNotNull(Teach.learn(Kind.HOMEWORK, page(one, mark = true)))
        val stored = Json.encodeToString(RegisterMap(rules = emptyList(), taught = listOf(rule)))
        for (word in listOf("Latino", "Bianchi", "Versione", "abc", "123")) assertFalse(word in stored, word)

        val items = scanner.read(Json.decodeFromString(stored), listOf(page(other, mark = false))).items
        assertEquals(listOf("Disegno" to "Neri", "Declinazioni" to "Bianchi", "Pagina 40" to "Rossi"), items.map { it.text to it.teacher })
        assertEquals(listOf("Arte", "Latino", "Storia"), items.map { it.subject })
        assertEquals(listOf(Day(2026, 12, 9), Day(2026, 12, 10), Day(2026, 12, 10)), items.map { it.date })
        assertEquals(Kind.TEST, scanner.read(Json.decodeFromString(stored), listOf(page(one, mark = false))).items[1].kind)
    }

    @Test fun votiInTabella() {
        fun table(mark: Boolean, vararg rows: List<String>) = Capture("https://r.example/voti", "text/html",
            "<table>" + rows.mapIndexed { i, r ->
                val f = listOf("DATE", "SUBJECT", "GRADE", "TEACHER")
                "<tr>" + r.mapIndexed { c, v -> "<td${if (mark && i == 0) " data-rp='${f[c]}'" else ""}>$v</td>" }.joinToString("") + "</tr>"
            }.joinToString("") + "</table>")
        val rule = assertNotNull(Teach.learn(Kind.GRADE, table(true, listOf("3/11", "Latino", "7+", "Bianchi"))))
        val map = RegisterMap(rules = emptyList(), taught = listOf(rule))
        val items = scanner.read(map, listOf(table(false, listOf("5/11", "Fisica", "5½", "Verdi"), listOf("6/11", "Arte", "Ottimo", "Neri")))).items
        assertEquals(listOf("5½" to 5.5, "Ottimo" to null), items.map { it.gradeRaw to it.gradeValue })
        assertEquals(listOf("Verdi", "Neri"), items.map { it.teacher })
    }

    @Test fun senzaTestoNonSiImpara() = assertNull(Teach.learn(Kind.HOMEWORK, page(one, mark = false)))
}
