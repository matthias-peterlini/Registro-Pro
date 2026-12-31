package registropro.app

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import registropro.scanner.Item
import registropro.scanner.Kind

/** Avvisa di voti, compiti e verifiche nuovi. Sullo schermo bloccato il contenuto non si vede. */
object Notifications {
    private const val CHANNEL = "novita"

    fun title(i: Item): String {
        val what = when (i.kind) {
            Kind.GRADE -> "Nuovo voto: ${i.gradeRaw}"
            Kind.HOMEWORK -> "Nuovi compiti"
            Kind.TEST -> "Nuova verifica"
            Kind.EVENT -> "Nuovo in agenda"
        }
        return i.subject?.let { "$what · $it" } ?: what
    }

    @SuppressLint("MissingPermission")
    fun show(context: Context, items: List<Item>) {
        if (items.isEmpty()) return
        val manager = context.getSystemService(NotificationManager::class.java)
        if (!manager.areNotificationsEnabled()) return
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Voti e compiti nuovi", NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE)
        fun send(id: Int, title: String, text: String) = manager.notify(
            id,
            Notification.Builder(context, CHANNEL).setSmallIcon(R.drawable.ic_grades).setContentTitle(title).setContentText(text)
                .setStyle(Notification.BigTextStyle().bigText(text)).setContentIntent(open).setAutoCancel(true)
                .setVisibility(Notification.VISIBILITY_PRIVATE).build(),
        )
        // Tante insieme (es. dopo una lunga pausa) diventano un riassunto.
        if (items.size > 4) send(1, "${items.size} novità sul registro", items.joinToString("\n") { title(it) })
        else items.forEach { send(it.hashCode(), title(it), it.text) }
    }
}
