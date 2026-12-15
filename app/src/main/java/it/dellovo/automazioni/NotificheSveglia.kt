package it.dellovo.automazioni

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * Riconosce quando una sveglia suona davvero: l'app Orologio, mentre suona, mostra una notifica
 * di categoria "sveglia" a schermo intero o fissa. Le altre notifiche vengono ignorate e non salvate.
 */
class NotificheSveglia : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val n = sbn.notification ?: return
        if (n.category != Notification.CATEGORY_ALARM) return
        val suona = n.fullScreenIntent != null ||
            (n.flags and (Notification.FLAG_ONGOING_EVENT or Notification.FLAG_FOREGROUND_SERVICE or Notification.FLAG_INSISTENT)) != 0
        val prefs = Prefs(this)
        prefs.ultimaSveglia = Azioni.ora() + " · " + nomeApp(sbn.packageName) + if (suona) "" else " (avviso, non la sveglia)"
        if (!suona || !prefs.sveglia) return
        // una volta sola per sveglia (anche se l'Orologio aggiorna la notifica o si rimanda)
        if (System.currentTimeMillis() - prefs.ultimoScatto < 10 * 60_000L) return
        prefs.ultimoScatto = System.currentTimeMillis()
        Azioni.suoneriaAlMassimo(this)
    }

    private fun nomeApp(pkg: String) = try {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
    } catch (e: Exception) { pkg }
}
