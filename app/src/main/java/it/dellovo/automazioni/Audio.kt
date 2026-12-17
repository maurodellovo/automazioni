package it.dellovo.automazioni

import android.app.NotificationManager
import android.content.Context
import android.media.AudioManager
import android.os.Build
import android.util.Log

/**
 * Combinazioni di suoni per chiamate (telefono e WhatsApp) e notifiche (messaggi e app, anche WhatsApp).
 * Livelli: 0 = suono, 1 = solo vibrazione, 2 = muto.
 * Su questo telefono suoneria e notifiche hanno lo stesso volume, quindi non tutte le coppie sono possibili:
 * - le notifiche non possono essere "più forti" delle chiamate;
 * - chiamate con suoneria e notifiche in sola vibrazione non si possono separare.
 * Le chiamate delle app (WhatsApp) Android le tratta come telefonate: seguono le chiamate.
 */
object Audio {
    private const val TAG = "Audio"
    val CHIAMATE = listOf("Suoneria", "Solo vibrazione", "Mute")
    val NOTIFICHE = listOf("Suono", "Solo vibrazione", "Mute")

    /** Coppie possibili (chiamate, notifiche). */
    val POSSIBILI = setOf(0 to 0, 0 to 2, 1 to 1, 1 to 2, 2 to 2)

    /** Data una scelta, restituisce la coppia possibile più vicina (cambiando l'altro valore). */
    fun aggiusta(chiamate: Int, notifiche: Int, cambiataChiamata: Boolean): Pair<Int, Int> {
        if ((chiamate to notifiche) in POSSIBILI) return chiamate to notifiche
        return if (cambiataChiamata) when (chiamate) {
            0 -> 0 to (if (notifiche == 1) 0 else notifiche)
            1 -> 1 to (if (notifiche == 0) 1 else notifiche)
            else -> 2 to 2
        } else when (notifiche) {
            0 -> 0 to 0
            1 -> 1 to 1
            else -> chiamate to 2
        }
    }

    fun descrivi(chiamate: Int, notifiche: Int) =
        "chiamate: ${CHIAMATE[chiamate].lowercase()}, notifiche: ${NOTIFICHE[notifiche].lowercase()}"

    /** Vero se la combinazione richiede Non disturbare (notifiche mute ma chiamate che si sentono). */
    fun usaNonDisturbare(chiamate: Int, notifiche: Int) = notifiche == 2 && chiamate != 2

    /** Applica la combinazione. Con volumeMax la suoneria va al massimo. */
    fun applica(ctx: Context, chiamate: Int, notifiche: Int, volumeMax: Boolean = false): String {
        val (c, n) = aggiusta(chiamate, notifiche, true)
        val nm = ctx.getSystemService(NotificationManager::class.java)
        val am = ctx.getSystemService(AudioManager::class.java)
        if (!nm.isNotificationPolicyAccessGranted) return "serve l'accesso a Non disturbare"
        return try {
            if (usaNonDisturbare(c, n)) {
                var cat = NotificationManager.Policy.PRIORITY_CATEGORY_CALLS or NotificationManager.Policy.PRIORITY_CATEGORY_REPEAT_CALLERS
                if (Build.VERSION.SDK_INT >= 28) cat = cat or
                    NotificationManager.Policy.PRIORITY_CATEGORY_ALARMS or NotificationManager.Policy.PRIORITY_CATEGORY_MEDIA
                // effetti visivi 0: le notifiche compaiono lo stesso, solo senza suono né vibrazione
                nm.notificationPolicy = NotificationManager.Policy(cat,
                    NotificationManager.Policy.PRIORITY_SENDERS_ANY, NotificationManager.Policy.PRIORITY_SENDERS_ANY, 0)
                nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
            } else if (nm.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL) {
                nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
            }
            am.ringerMode = when (c) { 0 -> AudioManager.RINGER_MODE_NORMAL; 1 -> AudioManager.RINGER_MODE_VIBRATE; else -> AudioManager.RINGER_MODE_SILENT }
            if (c == 0 && volumeMax) am.setStreamVolume(AudioManager.STREAM_RING, am.getStreamMaxVolume(AudioManager.STREAM_RING), 0)
            descrivi(c, n)
        } catch (e: Exception) { Log.w(TAG, e); "non è stato possibile cambiare i suoni" }
    }
}
