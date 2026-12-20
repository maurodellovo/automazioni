package it.dellovo.automazioni

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.util.Log

/**
 * Assistente Google all'avvio dell'auto, solo se si parte da casa:
 * l'ultimo parcheggio trovato da Luoghi (allo sgancio dal Bluetooth) deve essere "casa".
 * Si apre dopo il ritardo scelto, già in ascolto; si annulla se ci si scollega prima.
 */
object Assistente {
    private const val RC = 7301

    private fun pi(ctx: Context) = PendingIntent.getBroadcast(ctx, RC, Intent(ctx, AssistenteReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    /** Al collegamento dell'auto. Restituisce l'esito da mostrare (o null se l'opzione è spenta). */
    fun alCollegamento(ctx: Context): String? {
        val prefs = Prefs(ctx)
        if (!prefs.autoAssistente) return null
        val parcheggio = prefs.ultimoParcheggio
        if (parcheggio != "casa") return "Assistente no (parcheggio: ${if (parcheggio.isEmpty()) "non noto" else parcheggio})"
        val am = ctx.getSystemService(AlarmManager::class.java)
        val quando = System.currentTimeMillis() + prefs.autoAssistenteRitardo * 1000L
        try {
            if (Azioni.puoSveglieEsatte(ctx)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, quando, pi(ctx))
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, quando, pi(ctx))
        } catch (e: Exception) { Log.w("Assistente", e); return "Assistente: non programmato" }
        return "Assistente tra ${prefs.autoAssistenteRitardo} s"
    }

    /** Sceso dall'auto prima del ritardo: non si apre più. */
    fun annulla(ctx: Context) {
        ctx.getSystemService(AlarmManager::class.java).cancel(pi(ctx))
    }

    /** Apre l'Assistente in ascolto. Serve "Mostra sopra altre app" per aprirlo da sottofondo. */
    fun apri(ctx: Context): String {
        if (!Settings.canDrawOverlays(ctx)) return "Assistente: manca il permesso \"Mostra sopra altre app\""
        for (azione in listOf(Intent.ACTION_VOICE_COMMAND, "android.intent.action.ASSIST")) {
            try {
                ctx.startActivity(Intent(azione).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                return "Assistente Google aperto"
            } catch (e: Exception) { Log.w("Assistente", e) }
        }
        return "Assistente Google non trovato"
    }
}

class AssistenteReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val esito = Assistente.apri(ctx)
        Prefs(ctx).ultimo = Azioni.ora() + " · Auto: " + esito
    }
}
