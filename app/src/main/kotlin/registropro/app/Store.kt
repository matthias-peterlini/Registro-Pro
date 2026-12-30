package registropro.app

import android.content.Context
import android.util.AtomicFile
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import registropro.scanner.Item
import registropro.scanner.RegisterMap
import java.io.File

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
)

class Store(context: Context) {
    private val file = AtomicFile(File(context.filesDir, "registro.json"))
    private val json = Json { ignoreUnknownKeys = true }

    fun load(): Saved? = runCatching { json.decodeFromString<Saved>(file.readFully().decodeToString()) }.getOrNull()

    fun save(s: Saved) {
        val out = file.startWrite()
        try { out.write(json.encodeToString(s).encodeToByteArray()); file.finishWrite(out) } catch (e: java.io.IOException) { file.failWrite(out); throw e }
    }

    fun clear() = file.delete()
}
