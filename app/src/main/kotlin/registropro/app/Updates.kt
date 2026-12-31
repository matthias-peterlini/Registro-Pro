package registropro.app

import android.annotation.SuppressLint
import android.content.Context
import android.view.View
import android.webkit.CookieManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalTime
import java.util.concurrent.TimeUnit

/** Aggiorna i dati con una pagina invisibile, usando l'accesso già fatto. */
object Updates {
    private const val WORK = "aggiorna"

    /** Si scrive solo dal thread principale. */
    var running by mutableStateOf(false)
        private set

    fun schedule(context: Context) {
        val request = PeriodicWorkRequestBuilder<UpdateWorker>(2, TimeUnit.HOURS)
            .setInitialDelay(2, TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).setRequiresBatteryNotLow(true).build())
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    fun cancel(context: Context) { WorkManager.getInstance(context).cancelUniqueWork(WORK) }

    @SuppressLint("Range")
    suspend fun run(context: Context): Unit = withContext(Dispatchers.Main) {
        val store = Store.get(context)
        val before = store.saved
        if (running || before == null || before.demo) return@withContext
        running = true
        val scan = Scan()
        var web: RegisterWebView? = null
        try {
            web = RegisterWebView(context.applicationContext, scan)
            // Mai sullo schermo, ma con una misura vera: alcuni siti non disegnano nulla in una pagina 0×0.
            web.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2200, View.MeasureSpec.EXACTLY))
            web.layout(0, 0, 1080, 2200)
            scan.load = web::loadUrl
            // Si parte da una pagina con dati: quella iniziale spesso è il login anche quando si è già dentro.
            web.loadUrl(before.pages.firstOrNull() ?: before.startUrl)
            val after = combine(before, scan.run(before), System.currentTimeMillis())
            // Se nel frattempo il registro è stato scollegato o riletto, questo risultato non vale più.
            if (store.saved === before) store.save(after)
            CookieManager.getInstance().flush()
        } finally {
            scan.load = null
            web?.destroy()
            running = false
        }
    }

    /** In background nessuno controlla: nel dubbio si tengono i dati di prima e si segnala il problema. */
    fun combine(old: Saved, result: Scan.Result, now: Long): Saved = when (result) {
        Scan.Result.NeedsLogin -> old.copy(problem = Problem.LOGIN)
        Scan.Result.NotLoaded -> old // rete assente o sito giù: si riprova al prossimo giro
        Scan.Result.Nothing -> old.copy(problem = Problem.UNREADABLE)
        is Scan.Result.Done -> {
            val out = result.outcome
            val lost = out.items.none { it.isGrade } && old.items.any { it.isGrade } || out.items.all { it.isGrade } && old.items.any { !it.isGrade }
            if (out.relearned || lost) old.copy(problem = Problem.UNREADABLE)
            else old.copy(items = out.items, pages = out.pages, updatedAt = now, problem = if (out.unread > 0) Problem.PARTIAL else null)
        }
    }
}

class UpdateWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val saved = withContext(Dispatchers.Main) { Store.get(applicationContext).saved }
        // Senza accesso è inutile insistere, e di notte non arrivano voti.
        if (saved == null || saved.problem == Problem.LOGIN || LocalTime.now().hour !in 6..22) return Result.success()
        Updates.run(applicationContext)
        return Result.success()
    }
}
