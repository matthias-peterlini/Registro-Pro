package registropro.app.ui

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import registropro.app.AppModel
import registropro.app.Guide
import registropro.app.RegisterWebView
import registropro.app.Saved
import registropro.app.Screen
import registropro.app.Updates
import registropro.app.isGrade
import registropro.scanner.Navigator

@Composable
fun App(model: AppModel) {
    val snack = remember { SnackbarHostState() }
    AskNotifications(model.saved?.demo == false && model.screen == Screen.Home)
    LaunchedEffect(model.message) { model.message?.let { model.message = null; snack.showSnackbar(it) } }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box {
            when (val s = model.screen) {
                Screen.Welcome -> Welcome(model::connect, model::demo)
                is Screen.Browser -> Browser(model, s)
                is Screen.Check -> Check(s.kind, s.read, { model.confirm(s.found) }, { model.reject(s.found) })
                is Screen.Confirm -> Confirm(s.found, s.unread, { model.confirm(s.found) }, { model.reject(s.found) })
                Screen.Home -> model.saved?.let { Home(it, model::refresh, model::disconnect, model::login, Updates.running, teach = model::teach) }
            }
            SnackbarHost(snack, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().imePadding().padding(bottom = 84.dp))
        }
    }
}

@Composable
fun Welcome(connect: (String) -> Unit, demo: () -> Unit) {
    var link by rememberSaveable { mutableStateOf("") }
    Box(Modifier.fillMaxSize().safeDrawingPadding(), Alignment.Center) {
        Column(Modifier.widthIn(max = 480.dp).verticalScroll(rememberScrollState()).padding(24.dp), Arrangement.spacedBy(16.dp)) {
            Text("Il tuo registro,\nfinalmente bello.", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
            Text("Incolla il link del registro della tua scuola. Il login lo fai nella sua pagina, come sempre.",
                style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(link, { link = it }, Modifier.fillMaxWidth(), label = { Text("Link del registro") }, placeholder = { Text("web.registro.it/login") },
                singleLine = true, shape = MaterialTheme.shapes.medium,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go, autoCorrectEnabled = false),
                keyboardActions = KeyboardActions(onGo = { connect(link) }))
            Button({ connect(link) }, Modifier.fillMaxWidth().height(56.dp), enabled = link.isNotBlank()) { Text("Apri il registro") }
            TextButton(demo, Modifier.fillMaxWidth()) { Text("Prova con dati inventati") }
            Text("Voti e compiti restano su questo telefono. L'app non salva la tua password.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Browser(model: AppModel, s: Screen.Browser) {
    val context = LocalContext.current
    val web = remember(s) { RegisterWebView(context, s.scan).apply { loadUrl(s.url) } }
    DisposableEffect(web) {
        s.scan.load = web::loadUrl
        onDispose { s.scan.load = null; web.stopLoading(); web.destroy() }
    }
    val guide = model.guide
    GuideEffects(model, s, web)
    BackHandler { if (guide != null) { web.guide("stop()"); model.guide = null } else if (model.progress != null) model.stop() else if (web.canGoBack()) web.goBack() else model.back() }
    Scaffold(
        topBar = {
            TopAppBar(title = { Text(Navigator.hostOf(s.url).orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium) },
                navigationIcon = { TextButton(model::back) { Text("Chiudi") } })
        },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
                Column(Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(16.dp), Arrangement.spacedBy(12.dp)) {
                    val progress = model.progress
                    if (guide != null) GuideBar(guide, { model.guide = it }, { web.guide("stop()"); model.guide = null }, web::guide)
                    else if (progress != null) {
                        Text(progress, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        LinearProgressIndicator(Modifier.fillMaxWidth())
                        OutlinedButton(model::stop, Modifier.fillMaxWidth()) { Text("Ferma") }
                    } else {
                        Text(if (model.failed) "Qui non trovo voti o compiti. Apri tu la pagina giusta e riprova." else "Fai il login. Quando sei dentro, tocca Scansiona.",
                            style = MaterialTheme.typography.bodyMedium)
                        Button(model::scan, Modifier.fillMaxWidth().height(52.dp)) { Text("Scansiona") }
                        OutlinedButton({ model.guide = Guide() }, Modifier.fillMaxWidth()) { Text("Insegnami dove guardare") }
                        if (model.failed) TextButton({
                            val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, model.structure())
                            context.startActivity(Intent.createChooser(send, "Condividi la struttura anonima"))
                        }, Modifier.fillMaxWidth()) { Text("Condividi la struttura senza i tuoi dati") }
                    }
                }
            }
        },
    ) { pad -> AndroidView({ web }, Modifier.fillMaxSize().padding(pad)) }
}

@Composable
fun Confirm(found: Saved, unread: Int, yes: () -> Unit, no: () -> Unit) {
    BackHandler(onBack = no)
    val grades = found.items.filter { it.isGrade }.sortedByDescending { it.date }
    val work = found.items.filter { !it.isGrade }.sortedByDescending { it.date }
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        LazyColumn(Modifier.weight(1f).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                Text(if (grades.isEmpty()) "Sono questi i tuoi impegni?" else "Sono questi i tuoi voti?", Modifier.padding(top = 24.dp), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                Text("Trovati ${plural(grades.size, "voto", "voti")} e ${plural(work.size, "impegno", "impegni")}. Confrontane qualcuno con il registro.",
                    Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (unread > 0) Notice("Alcune righe non si leggono: potrebbe mancare qualcosa.")
                if (grades.isEmpty()) Notice("Non ho trovato voti. Se ne hai, rispondi no e apri tu la loro pagina.")
                if (work.isEmpty()) Notice("Non ho trovato compiti o verifiche.")
            }
            items(grades.take(6)) { GradeRow(it, showSubject = true) }
            if (work.isNotEmpty()) item { SectionTitle("Compiti e verifiche") }
            items(work.take(4)) { WorkRow(it, showDate = true) }
        }
        Row(Modifier.fillMaxWidth().padding(20.dp), Arrangement.spacedBy(12.dp)) {
            OutlinedButton(no, Modifier.weight(1f).height(56.dp)) { Text("No") }
            Button(yes, Modifier.weight(2f).height(56.dp)) { Text("Sì, sono giusti") }
        }
    }
}

fun plural(n: Int, one: String, many: String) = "$n ${if (n == 1) one else many}"
