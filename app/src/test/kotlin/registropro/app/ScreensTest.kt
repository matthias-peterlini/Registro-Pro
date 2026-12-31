package registropro.app

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import registropro.app.ui.AppTheme
import registropro.app.ui.Confirm
import registropro.app.ui.Home
import registropro.app.ui.SubjectDetail
import registropro.app.ui.Welcome
import registropro.scanner.Capture
import registropro.scanner.Scanner
import java.time.LocalDate

/** Disegna le schermate vere con i dati di prova; le immagini finiscono in build/schermate. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "it-w411dp-h891dp-xxhdpi")
class ScreensTest {
    @get:Rule val compose = createComposeRule()
    private val today = LocalDate.now()
    private val scanner = Scanner(today.toDay())
    private val demo = listOf(Demo.page(today)).let { p -> scanner.learn(p).let { Saved(Demo.URL, it, scanner.read(it, p).items, updatedAt = 0, demo = true) } }

    private fun shot(name: String, dark: Boolean = false, content: @Composable () -> Unit) {
        compose.setContent { AppTheme(dark) { Surface(color = MaterialTheme.colorScheme.background) { content() } } }
        compose.onRoot().captureRoboImage("build/schermate/$name.png")
    }

    @Test fun laDemoSiLeggeTutta() = assertEquals(12 to 6, demo.items.partition { it.isGrade }.let { it.first.size to it.second.size })
    @Test fun benvenuto() = shot("benvenuto") { Welcome({}, {}) }
    @Test fun conferma() = shot("conferma") { Confirm(demo, 0, {}, {}) }
    @Test fun oggi() { shot("oggi") { Home(demo, {}, {}) }; compose.onNodeWithText("Media generale").assertExists() }
    @Test fun oggiScuro() = shot("oggi-scuro", dark = true) { Home(demo, {}, {}) }
    @Test fun loginScaduto() = shot("login-scaduto") { Home(demo.copy(demo = false, problem = Problem.LOGIN, updatedAt = System.currentTimeMillis()), {}, {}) }
    @Test fun aggiorna() = shot("aggiorna") { Home(demo.copy(demo = false), {}, {}, updating = true) }
    @Test fun voti() = shot("voti") { Home(demo, {}, {}, startTab = 1) }
    @Test fun agenda() = shot("agenda") { Home(demo, {}, {}, startTab = 2) }
    @Test fun materia() = shot("materia") { SubjectDetail("Matematica", demo.items.filter { it.isGrade && it.subject == "Matematica" }.reversed()) }

    @Test fun laSessioneSegueILinkEIgnoraGliAltri() {
        val s = ScanSession()
        s.pageStarted("https://r.example/home")
        s.onMessage("""{"type":"html","url":"https://r.example/home","body":"<p>ciao</p>","links":[{"href":"https://r.example/voti","text":"Voti"},{"href":"https://r.example/esci","text":"Esci"}]}""", "https://r.example/home")
        s.onMessage("non è json", "https://r.example/home")
        assertEquals("https://r.example/voti", s.next()?.href)
        assertEquals(null, s.next())
        assertEquals(1, s.captures.size)
        s.onMessage("""{"type":"login"}""", "https://r.example/voti")
        assertTrue(s.needsLogin)
    }

    @Test fun inBackgroundNelDubbioRestanoIDatiDiPrima() {
        fun done(items: List<registropro.scanner.Item>, relearned: Boolean = false, unread: Int = 0) =
            Updates.combine(demo, Scan.Result.Done(ScanSession.Outcome(demo.map, items, listOf("p"), unread, relearned)), 99)
        val less = demo.items.drop(1)
        assertEquals(less to 99L, done(less).let { it.items to it.updatedAt })
        assertEquals(null, done(less).problem)
        assertEquals(Problem.PARTIAL, done(less, unread = 1).problem)
        for (bad in listOf(done(less, relearned = true), done(demo.items.filter { it.isGrade }), done(demo.items.filter { !it.isGrade }), Updates.combine(demo, Scan.Result.Nothing, 99))) {
            assertEquals(demo.items, bad.items)
            assertEquals(demo.updatedAt, bad.updatedAt)
            assertEquals(Problem.UNREADABLE, bad.problem)
        }
        assertEquals(demo.copy(problem = Problem.LOGIN), Updates.combine(demo, Scan.Result.NeedsLogin, 99))
        assertEquals(demo, Updates.combine(demo, Scan.Result.NotLoaded, 99))
    }

    @Test fun laMappaNotaSiRiusaSeFunziona() {
        val s = ScanSession()
        val c: Capture = Demo.page(today)
        s.onMessage(kotlinx.serialization.json.Json.encodeToString(BridgeMessage.serializer(), BridgeMessage("html", c.url, c.body)), Demo.URL)
        val out = s.finish(scanner, demo.map)
        assertEquals(false, out.relearned)
        assertEquals(demo.items, out.items)
        assertEquals(listOf(Demo.URL), out.pages)
    }
}
