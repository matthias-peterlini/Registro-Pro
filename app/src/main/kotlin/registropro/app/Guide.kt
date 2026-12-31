package registropro.app

import registropro.scanner.Field
import registropro.scanner.Kind

/** A che punto è la guida. Senza [kind] si sta scegliendo cosa insegnare; al passo 0 si apre la sezione. */
data class Guide(val kind: Kind? = null, val step: Int = 0, val done: Set<Field> = emptySet()) {
    class Step(val field: Field, val ask: String, val optional: Boolean = false)

    val steps: List<Step> get() = if (kind == Kind.GRADE) listOf(
        Step(Field.GRADE, "Tocca un voto"),
        Step(Field.SUBJECT, "Tocca la materia di quel voto"),
        Step(Field.DATE, "Tocca la data di quel voto"),
        Step(Field.TEACHER, "Tocca il nome dell'insegnante", optional = true),
        Step(Field.TEXT, "Tocca il commento o la descrizione", optional = true),
    ) else listOf(
        Step(Field.TEXT, if (kind == Kind.TEST) "Tocca il testo di una verifica" else "Tocca il testo di un compito"),
        Step(Field.SUBJECT, "Tocca la materia", optional = true),
        Step(Field.DATE, "Tocca la data (anche se è un titolo più in alto)"),
        Step(Field.TEACHER, "Tocca il nome dell'insegnante", optional = true),
    )

    /** Il passo da fare adesso, o null se la guida non è ancora partita o è finita. */
    val current: Step? get() = if (kind == null) null else steps.getOrNull(step - 1)
    val finished get() = kind != null && step > steps.size

    fun next() = copy(step = step + 1)
    fun picked(field: Field) = if (current?.field == field) copy(step = step + 1, done = done + field) else this
}
