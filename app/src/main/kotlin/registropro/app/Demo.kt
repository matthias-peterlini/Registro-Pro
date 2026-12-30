package registropro.app

import registropro.scanner.Capture
import java.time.LocalDate

/** Un registro inventato, letto dallo scanner vero: serve a vedere l'app senza fare login. */
object Demo {
    const val URL = "https://demo.example/home"

    fun page(today: LocalDate): Capture {
        val grades = listOf(
            listOf("Matematica", 3, "7+", "Equazioni di secondo grado"), listOf("Matematica", 24, "6½", "Un po' incerto sulla teoria"), listOf("Matematica", 41, "5", "Disequazioni"),
            listOf("Italiano", 6, "8", "Analisi del testo"), listOf("Italiano", 30, "7/8", "Dante, canto I"),
            listOf("Storia", 9, "8-", "Il Trecento"), listOf("Storia", 37, "7", "I Comuni"),
            listOf("Inglese", 12, "5½", "Reading comprehension"), listOf("Inglese", 33, "6-", "Present perfect"),
            listOf("Informatica", 5, "9", "Laboratorio sui cicli"), listOf("Informatica", 27, "10", "Codifica dei numeri"),
            listOf("Scienze motorie", 15, "Ottimo", "Corsa di resistenza"),
        )
        val work = listOf(
            listOf("Matematica", 1, "Compiti", "Esercizi 12, 13 e 14 a pag. 87"), listOf("Italiano", 1, "Compiti", "Leggere il canto III e fare la parafrasi"),
            listOf("Storia", 2, "Verifica", "Verifica sul Trecento, capitoli 4 e 5"), listOf("Inglese", 4, "Compiti", "Ripassare i verbi irregolari"),
            listOf("Informatica", 6, "Compiti", "Completare la relazione di laboratorio"), listOf("Matematica", 9, "Verifica", "Compito in classe sulle disequazioni"),
        )
        val g = grades.joinToString("") { (s, d, v, t) -> "<tr><td>${today.minusDays((d as Int).toLong())}</td><td>$s</td><td>$v</td><td>$t</td></tr>" }
        val w = work.joinToString("") { (s, d, k, t) -> "<tr><td>${today.plusDays((d as Int).toLong())}</td><td>$s</td><td>$k</td><td>$t</td></tr>" }
        return Capture(URL, "text/html", """<h2>Voti</h2><table><tr><th>Data</th><th>Materia</th><th>Voto</th><th>Note</th></tr>$g</table>
            <h2>Agenda</h2><table><tr><th>Data</th><th>Materia</th><th>Tipo</th><th>Descrizione</th></tr>$w</table>""")
    }
}
