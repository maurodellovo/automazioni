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

    /** Modi di apertura: i telefoni (e Assistente/Gemini) rispondono in modo diverso, si sceglie quello che funziona. */
    val METODI = listOf(
        "Assistente vocale (VOICE_ASSIST)" to { Intent("android.intent.action.VOICE_ASSIST") },
        "Comando vocale (VOICE_COMMAND)" to { Intent(Intent.ACTION_VOICE_COMMAND) },
        "Ricerca vocale a mani libere" to { Intent(android.speech.RecognizerIntent.ACTION_VOICE_SEARCH_HANDS_FREE) },
        "App Google, ricerca vocale" to { Intent(Intent.ACTION_VOICE_COMMAND).setPackage("com.google.android.googlequicksearchbox") },
        "Assistente (ASSIST)" to { Intent(Intent.ACTION_ASSIST) },
    )

    /** Apre l'Assistente in ascolto con il modo scelto (o quello indicato). Serve "Mostra sopra altre app" da sottofondo. */
    fun apri(ctx: Context, metodo: Int = Prefs(ctx).autoAssistenteMetodo, daSottofondo: Boolean = true): String {
        if (daSottofondo && !Settings.canDrawOverlays(ctx)) return "Assistente: manca il permesso \"Mostra sopra altre app\""
        val (nome, crea) = METODI.getOrElse(metodo) { METODI[0] }
        return try {
            ctx.startActivity(crea().addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            "Avviato: $nome"
        } catch (e: Exception) { Log.w("Assistente", e); "Non disponibile: $nome" }
    }
}

class AssistenteReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val esito = Assistente.apri(ctx)
        Prefs(ctx).ultimo = Azioni.ora() + " · Auto: " + esito
    }
}
