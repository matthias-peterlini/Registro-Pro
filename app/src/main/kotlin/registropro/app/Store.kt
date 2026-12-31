package registropro.app

import android.content.Context
import android.util.AtomicFile
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import registropro.scanner.Item
import registropro.scanner.RegisterMap
import java.io.File

/** Perché l'ultimo aggiornamento non è andato del tutto bene. */
@Serializable
enum class Problem { LOGIN, UNREADABLE, PARTIAL }

/** Tutto quello che l'app ricorda. Niente password e niente cookie: quelli restano nella WebView. */
@Serializable
data class Saved(
    val startUrl: String,
    val map: RegisterMap,
    val items: List<Item>,
    /** Pagine dove c'erano dati, da riaprire quando si aggiorna. */
    val pages: List<String> = emptyList(),
    val updatedAt: Long,
    val demo: Boolean = false,
    val problem: Problem? = null,
    /** Indirizzi da cui sono arrivati i dati: si possono riscaricare senza aprire il sito. */
    val sources: List<String> = emptyList(),
)

/** Unico per tutta l'app: lo usano le schermate e gli aggiornamenti in background. */
class Store private constructor(context: Context) {
    private val file = AtomicFile(File(context.filesDir, "registro.json"))
    private val json = Json { ignoreUnknownKeys = true }

    /** Si legge e si scrive solo dal thread principale. */
    var saved by mutableStateOf(load())
        private set

    private fun load(): Saved? = runCatching { json.decodeFromString<Saved>(file.readFully().decodeToString()) }.getOrNull()

    fun save(s: Saved) {
        if (s.demo) { saved = s; return }
        val out = file.startWrite()
        try { out.write(json.encodeToString(s).encodeToByteArray()); file.finishWrite(out) } catch (e: java.io.IOException) { file.failWrite(out); throw e }
        saved = s
    }

    fun clear() { file.delete(); saved = null }

    companion object {
        @Volatile private var instance: Store? = null
        fun get(context: Context) = instance ?: synchronized(this) { instance ?: Store(context.applicationContext).also { instance = it } }
    }
}
