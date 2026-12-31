package registropro.scanner

import kotlinx.serialization.Serializable

/** Una risposta vista dall'app mentre lo studente naviga nel suo registro. */
class Capture(val url: String, val contentType: String, val body: String)

enum class Kind { GRADE, HOMEWORK, TEST, EVENT }

@Serializable
data class Item(
    val kind: Kind,
    val subject: String?,
    val date: Day,
    val text: String,
    /** Il voto com'è scritto nel registro ("7+", "Ottimo"). */
    val gradeRaw: String? = null,
    /** Il voto in numero, o null se è un giudizio o se è ambiguo. */
    val gradeValue: Double? = null,
    val countsForAverage: Boolean = true,
    val confidence: Double,
    val teacher: String? = null,
) {
    /** Se è true l'app deve chiedere conferma invece di mostrarlo come certo. */
    val needsCheck get() = confidence < 0.7
}

enum class Role { DATE, SUBJECT, GRADE, GRADE_NUMBER, TEXT, TYPE, COUNTS }

/**
 * Dove si trova un tipo di dato. Contiene solo struttura (tag, classi, chiavi JSON,
 * etichette di un vocabolario fisso), mai i valori letti.
 */
@Serializable
data class Rule(
    val locator: String,
    val grades: Boolean,
    val roles: Map<Role, String>,
    /** Codici opachi del registro (es. tipo=2) e cosa significano. */
    val typeCodes: Map<String, Kind> = emptyMap(),
    val confidence: Double,
)

@Serializable
data class RegisterMap(val version: Int = 1, val rules: List<Rule>, val taught: List<Taught> = emptyList())

class ScanResult(
    val items: List<Item>,
    /** Regole senza riscontro: sezione vuota, oppure il registro ha cambiato forma. */
    val missing: List<Rule>,
    /** Regole trovate, ma con troppi valori illeggibili: la mappa va rifatta. */
    val broken: List<Rule>,
    /** Righe trovate ma non lette. Se non è zero l'app deve dirlo: potrebbe mancare un voto. */
    val unread: Int,
)
