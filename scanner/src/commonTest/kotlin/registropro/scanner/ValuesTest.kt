package registropro.scanner

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ValuesTest {
    private val dates = Dates(Day(2026, 12, 1))

    @Test fun voti() {
        val expected = mapOf(
            "7" to 7.0, "10" to 10.0, "7+" to 7.25, "7-" to 6.75, "6½" to 6.5, "6 1/2" to 6.5, "6,5" to 6.5, "7.25" to 7.25,
            "7/8" to 7.5, "8/10" to 8.0, "7 e mezzo" to 7.5,
        )
        for ((text, value) in expected) assertEquals(value, Grades.parse(text)?.value, text)
        for (text in listOf("11", "10+", "3B", "pag. 7", "", "12/11")) assertNull(Grades.parse(text), text)
        assertEquals(false, Grades.parse("9/10")?.sure)
        assertNull(Grades.parse("Ottimo")!!.value)
    }

    @Test fun date() {
        val expected = mapOf(
            "03/12/2026" to Day(2026, 12, 3), "3-12-26" to Day(2026, 12, 3), "giovedì 3 dicembre" to Day(2026, 12, 3),
            "12 gen" to Day(2027, 1, 12), "2026-12-03" to Day(2026, 12, 3), "domani" to Day(2026, 12, 2),
            "2026-12-02T23:00:00Z" to Day(2026, 12, 3), "2026-10-07T22:00:00Z" to Day(2026, 10, 8),
            "2026-12-03T08:00:00+01:00" to Day(2026, 12, 3),
        )
        for ((text, day) in expected) assertEquals(day, dates.whole(text), text)
        for (text in listOf("31/02/2026", "Verifica del 3 dicembre", "12", "7+")) assertNull(dates.whole(text), text)
        assertEquals(Day(2026, 12, 9), dates.find("Assegnato il 3/12 per il 9/12")?.value)
    }

    @Test fun giorniAvantiEIndietro() {
        for (n in 0L..40000L step 13) assertEquals(n, Day.ofEpochDay(n).toEpochDay())
        assertEquals(20790L, Day(2026, 12, 3).toEpochDay())
    }
}
