package registropro.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import registropro.app.Problem
import registropro.app.R
import registropro.app.Saved
import registropro.app.isGrade
import registropro.scanner.Day
import registropro.scanner.Item
import registropro.scanner.Kind
import registropro.scanner.Stats
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

private val Tabs = listOf("Oggi" to R.drawable.ic_today, "Voti" to R.drawable.ic_grades, "Agenda" to R.drawable.ic_agenda)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Home(saved: Saved, refresh: () -> Unit, disconnect: () -> Unit, login: () -> Unit = {}, updating: Boolean = false, startTab: Int = 0, teach: () -> Unit = {}) {
    var tab by rememberSaveable { mutableIntStateOf(startTab) }
    var subject by rememberSaveable { mutableStateOf<String?>(null) }
    var askDisconnect by rememberSaveable { mutableStateOf(false) }
    val grades = saved.items.filter { it.isGrade }.sortedByDescending { it.date }
    val work = saved.items.filter { !it.isGrade }.sortedBy { it.date }
    Scaffold(
        topBar = {
            TopAppBar(title = {
                Column {
                    Text(Tabs[tab].first, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text(if (updating) "Aggiorno…" else if (saved.demo) "Dati inventati" else "Aggiornato ${updated(saved.updatedAt)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }, actions = {
                FilledTonalIconButton(refresh, enabled = !updating) {
                    if (updating) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) else Icon(painterResource(R.drawable.ic_refresh), "Aggiorna")
                }
                IconButton({ askDisconnect = true }) { Icon(painterResource(R.drawable.ic_leave), "Scollega il registro") }
            })
        },
        bottomBar = {
            NavigationBar {
                Tabs.forEachIndexed { i, (name, icon) -> NavigationBarItem(tab == i, { tab = i }, { Icon(painterResource(icon), null) }, label = { Text(name) }) }
            }
        },
    ) { pad ->
        val list = Modifier.fillMaxSize()
        val space = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp)
        Column(Modifier.fillMaxSize().padding(pad)) {
        saved.problem?.let { ProblemCard(it, login) }
        when (tab) {
            0 -> LazyColumn(list, contentPadding = space, verticalArrangement = Arrangement.spacedBy(10.dp)) { today(grades, work) }
            1 -> LazyColumn(list, contentPadding = space, verticalArrangement = Arrangement.spacedBy(10.dp)) { subjects(grades) { subject = it }; if (!saved.demo) item { TeachLink(teach) } }
            else -> Agenda(work, list, space, teach.takeIf { !saved.demo })
        }
        }
    }
    subject?.let { s ->
        ModalBottomSheet({ subject = null }) { SubjectDetail(s, grades.filter { (it.subject ?: NO_SUBJECT).equals(s, true) }) }
    }
    if (askDisconnect) AlertDialog({ askDisconnect = false },
        confirmButton = { TextButton({ askDisconnect = false; disconnect() }) { Text("Scollega") } },
        dismissButton = { TextButton({ askDisconnect = false }) { Text("Annulla") } },
        title = { Text("Scollegare il registro?") }, text = { Text("Voti, compiti e accesso vengono cancellati da questo telefono. Sul registro non cambia nulla.") })
}

@Composable
private fun ProblemCard(p: Problem, open: () -> Unit) =
    Surface(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.tertiaryContainer) {
        Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(when (p) {
                Problem.LOGIN -> "Il registro chiede di nuovo il login. Intanto vedi gli ultimi dati."
                Problem.UNREADABLE -> "Non riesco ad aggiornare: il registro sembra cambiato."
                Problem.PARTIAL -> "Alcune righe non si leggono: controlla sul registro."
            }, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            TextButton(open) { Text(if (p == Problem.LOGIN) "Accedi" else "Apri", color = MaterialTheme.colorScheme.onTertiaryContainer) }
        }
    }

private fun LazyListScope.today(grades: List<Item>, work: List<Item>) {
    val now = LocalDate.now()
    val next = work.filter { !it.date.local().isBefore(now) }
    item { AverageCard(grades) }
    next.firstOrNull { it.kind == Kind.TEST }?.let { t -> item { NextTest(t, now) } }
    item { SectionTitle("Da fare") }
    val todo = next.filter { it.kind != Kind.TEST }.take(4)
    if (todo.isEmpty()) item { Empty("Niente compiti in arrivo.") }
    items(todo) { WorkRow(it, showDate = true) }
    if (grades.isNotEmpty()) item { SectionTitle("Ultimi voti") }
    items(grades.take(4)) { GradeRow(it, showSubject = true) }
}

private fun LazyListScope.subjects(grades: List<Item>, open: (String) -> Unit) {
    if (grades.isEmpty()) item { Empty("Ancora nessun voto. Quando arriva, tocca Aggiorna.") }
    items(grades.groupBy { (it.subject ?: NO_SUBJECT).lowercase() }.values.sortedBy { (it.first().subject ?: "zz").lowercase() }) { g ->
        val name = pretty(g.first().subject ?: NO_SUBJECT)
        Surface({ open(g.first().subject ?: NO_SUBJECT) }, Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerLow) {
            Row(Modifier.padding(16.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(g.take(5).joinToString("   ") { it.gradeRaw.orEmpty() }, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Ring(Stats.average(g), 56)
            }
        }
    }
}

@Composable
private fun Agenda(work: List<Item>, modifier: Modifier, space: PaddingValues, teach: (() -> Unit)?) {
    var onlyTests by rememberSaveable { mutableStateOf(false) }
    val now = LocalDate.now()
    val days = work.filter { !it.date.local().isBefore(now) && (!onlyTests || it.kind == Kind.TEST) }.groupBy { it.date }
    LazyColumn(modifier, contentPadding = space, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { FilterChip(onlyTests, { onlyTests = !onlyTests }, { Text("Solo verifiche") }) }
        if (days.isEmpty()) item { Empty(if (onlyTests) "Nessuna verifica in arrivo." else "Niente in agenda.") }
        days.forEach { (day, list) ->
            item { SectionTitle(dayName(day, now)) }
            items(list) { WorkRow(it, showDate = false) }
        }
        if (teach != null) item { TeachLink(teach) }
    }
}

@Composable
private fun TeachLink(teach: () -> Unit) = TextButton(teach, Modifier.fillMaxWidth()) { Text("Manca qualcosa? Insegnami dove guardare") }

@Composable
private fun AverageCard(grades: List<Item>) {
    val avg = Stats.overall(grades)
    Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.primary) {
        Row(Modifier.padding(24.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Media generale", style = MaterialTheme.typography.titleMedium)
                Text(avg?.let(::num) ?: "–", style = MaterialTheme.typography.displayLarge, fontWeight = FontWeight.Bold)
                Text("Calcolata sui voti trovati, senza pesi", style = MaterialTheme.typography.bodySmall)
            }
            val low = grades.groupBy { it.subject?.lowercase() }.values.count { (Stats.average(it) ?: 10.0) < 6 }
            Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.onPrimary, contentColor = MaterialTheme.colorScheme.primary) {
                Text(if (avg == null) "Nessun voto" else if (low == 0) "Tutto sopra il 6" else plural(low, "materia sotto", "materie sotto"), Modifier.padding(14.dp, 8.dp), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun NextTest(t: Item, now: LocalDate) = Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.tertiaryContainer) {
    Row(Modifier.padding(20.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
        val days = ChronoUnit.DAYS.between(now, t.date.local())
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(if (days == 0L) "Oggi" else "$days", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
            if (days > 0) Text(if (days == 1L) "giorno" else "giorni", style = MaterialTheme.typography.labelMedium)
        }
        Column {
            Text("Prossima verifica: ${pretty(t.subject ?: NO_SUBJECT)}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(t.text, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
fun SubjectDetail(subject: String, grades: List<Item>) {
    var target by rememberSaveable { mutableIntStateOf(7) }
    LazyColumn(Modifier.navigationBarsPadding().padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Text(pretty(subject), Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Ring(Stats.average(grades), 72)
            }
        }
        if (Stats.average(grades) != null) item {
            Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainer) {
                Column(Modifier.padding(16.dp), Arrangement.spacedBy(4.dp)) {
                    Text("Che media vuoi?", style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { (6..9).forEach { t -> FilterChip(target == t, { target = t }, { Text("$t") }) } }
                    val need = Stats.needed(grades, target.toDouble())
                    Text(when {
                        need > 10 -> "Con un voto solo non ci arrivi: ne servono di più."
                        need <= 2 -> "Ci sei già, quasi qualunque voto va bene."
                        else -> "Al prossimo voto ti serve almeno ${num(kotlin.math.ceil(need * 4) / 4)}."
                    }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        items(grades) { GradeRow(it, showSubject = false) }
    }
}

@Composable
fun GradeRow(g: Item, showSubject: Boolean) = RowCard {
    val (bg, fg) = gradeColors(g.gradeValue)
    Box(Modifier.widthIn(min = 56.dp).heightIn(min = 48.dp).clip(RoundedCornerShape(16.dp)).background(bg).padding(horizontal = 12.dp, vertical = 10.dp), Alignment.Center) {
        Text(g.gradeRaw.orEmpty(), color = fg, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }
    Column(Modifier.weight(1f)) {
        val title = if (showSubject) pretty(g.subject ?: NO_SUBJECT) else g.text.ifBlank { "Voto" }
        Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        val notes = listOfNotNull(shortDate(g.date), g.text.takeIf { showSubject && it.isNotBlank() }, g.teacher, "non fa media".takeIf { !g.countsForAverage }, CHECK.takeIf { g.needsCheck })
        Text(notes.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun WorkRow(w: Item, showDate: Boolean) = RowCard {
    val test = w.kind == Kind.TEST
    Box(Modifier.size(12.dp).clip(CircleShape).background(if (test) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary))
    Column(Modifier.weight(1f)) {
        val kind = when (w.kind) { Kind.TEST -> "Verifica"; Kind.HOMEWORK -> "Compito"; else -> "Evento" }
        val top = listOfNotNull(w.subject?.let(::pretty), kind, w.teacher, shortDate(w.date).takeIf { showDate }, CHECK.takeIf { w.needsCheck })
        Text(top.joinToString(" · "), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(w.text, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun RowCard(content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) =
    Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Row(Modifier.padding(14.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically, content)
    }

@Composable
private fun Ring(avg: Double?, size: Int) = Box(contentAlignment = Alignment.Center) {
    val color = if (avg != null && avg < 6) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    CircularProgressIndicator({ ((avg ?: 0.0) / 10).toFloat() }, Modifier.size(size.dp), color = color, strokeWidth = 6.dp, trackColor = MaterialTheme.colorScheme.surfaceContainerHighest, strokeCap = StrokeCap.Round)
    Text(avg?.let(::num) ?: "–", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
}

@Composable
fun SectionTitle(s: String) = Text(s, Modifier.padding(start = 4.dp, top = 12.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

@Composable
private fun Empty(s: String) = Text(s, Modifier.padding(4.dp, 12.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
fun Notice(s: String) = Surface(Modifier.fillMaxWidth().padding(vertical = 4.dp), shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.tertiaryContainer) {
    Text(s, Modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun gradeColors(v: Double?): Pair<Color, Color> = with(MaterialTheme.colorScheme) {
    when { v == null -> surfaceContainerHighest to onSurface; v < 6 -> errorContainer to onErrorContainer; else -> primaryContainer to onPrimaryContainer }
}

private const val NO_SUBJECT = "Materia non indicata"
private const val CHECK = "da controllare"
private val Italian = Locale.ITALIAN
private fun Day.local(): LocalDate = LocalDate.of(year, month, day)
private fun num(v: Double) = String.format(Italian, "%.2f", v).trimEnd('0').trimEnd(',')
private fun shortDate(d: Day) = d.local().format(DateTimeFormatter.ofPattern("EEE d MMM", Italian))

private fun dayName(d: Day, now: LocalDate) = when (ChronoUnit.DAYS.between(now, d.local())) {
    0L -> "Oggi"
    1L -> "Domani"
    else -> d.local().format(DateTimeFormatter.ofPattern("EEEE d MMMM", Italian)).replaceFirstChar { it.uppercase() }
}

private fun updated(ms: Long): String {
    val t = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault())
    return if (t.toLocalDate() == LocalDate.now()) "alle ${t.format(DateTimeFormatter.ofPattern("HH:mm"))}" else "il ${t.format(DateTimeFormatter.ofPattern("d MMMM", Italian))}"
}

/** I registri urlano le materie in maiuscolo; le sigle corte (TPSIT) restano com'erano. */
private fun pretty(s: String) = if (s.length > 5 && s == s.uppercase()) s.lowercase().replaceFirstChar { it.uppercase() } else s
