package registropro.app.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import registropro.app.AppModel
import registropro.app.Guide
import registropro.app.RegisterWebView
import registropro.app.Screen
import registropro.scanner.Item
import registropro.scanner.Kind

/** Tiene allineati pagina e guida: dice alla pagina quale campo aspettare e raccoglie i tocchi. */
@Composable
internal fun GuideEffects(model: AppModel, s: Screen.Browser, web: RegisterWebView) {
    val guide = model.guide
    val session = s.scan.session
    LaunchedEffect(guide?.kind, guide?.step) {
        val g = guide ?: return@LaunchedEffect
        g.current?.let { web.guide("pick('${it.field.name}')") }
        if (g.finished) web.guide("send()")
    }
    LaunchedEffect(session.picked) { session.picked?.let { (field, _) -> model.guide = model.guide?.picked(field) } }
    LaunchedEffect(session.example) {
        val kind = model.guide?.kind ?: return@LaunchedEffect
        session.example?.let { model.learned(kind, it) }
    }
}

/** La barra in basso durante la guida. */
@Composable
fun GuideBar(guide: Guide, change: (Guide) -> Unit, cancel: () -> Unit, page: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val kind = guide.kind
        val step = guide.current
        when {
            kind == null -> {
                Text("Cosa vuoi insegnarmi?", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for ((k, name) in listOf(Kind.HOMEWORK to "Compiti", Kind.TEST to "Verifiche", Kind.GRADE to "Voti"))
                        Button({ change(Guide(k)) }, Modifier.weight(1f)) { Text(name, maxLines = 1) }
                }
            }
            guide.step == 0 -> {
                Text("Apri la sezione ${section(kind)} del registro, poi tocca Avanti.", style = MaterialTheme.typography.titleMedium)
                Button({ change(guide.next()) }, Modifier.fillMaxWidth().height(52.dp)) { Text("Avanti") }
            }
            step != null -> {
                Text("Passo ${guide.step} di ${guide.steps.size}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                Text(step.ask, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                if (step.optional) OutlinedButton({ change(guide.next()) }, Modifier.fillMaxWidth()) { Text("Non c'è, salta") }
            }
            else -> Text("Leggo la pagina…", style = MaterialTheme.typography.titleMedium)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(cancel) { Text("Annulla") }
            if (kind != null && guide.step > 0) TextButton({ page("stop()"); change(Guide(kind)) }) { Text("Ricomincia") }
        }
    }
}

private fun section(kind: Kind) = when (kind) { Kind.GRADE -> "dei voti"; Kind.TEST -> "delle verifiche"; else -> "dei compiti" }

@Composable
fun Check(kind: Kind, read: List<Item>, yes: () -> Unit, no: () -> Unit) {
    BackHandler(onBack = no)
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        LazyColumn(Modifier.weight(1f).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                Text("Ho capito bene?", Modifier.padding(top = 24.dp), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text("Dal tuo esempio leggo ${plural(read.size, "riga", "righe")}.", Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items(read.sortedByDescending { it.date }.take(12)) { if (kind == Kind.GRADE) GradeRow(it, showSubject = true) else WorkRow(it, showDate = true) }
        }
        Row(Modifier.fillMaxWidth().padding(20.dp), Arrangement.spacedBy(12.dp)) {
            OutlinedButton(no, Modifier.weight(1f).height(56.dp)) { Text("No") }
            Button(yes, Modifier.weight(2f).height(56.dp)) { Text("Sì, è giusto") }
        }
    }
}

/** Da Android 13 le notifiche vanno chieste: lo si fa quando c'è un registro vero collegato. */
@Composable
internal fun AskNotifications(now: Boolean) {
    if (Build.VERSION.SDK_INT < 33) return
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(now) { if (now) ask.launch(Manifest.permission.POST_NOTIFICATIONS) }
}
