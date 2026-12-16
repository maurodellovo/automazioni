package it.dellovo.automazioni

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import android.widget.RemoteViews
import android.widget.Toast
import java.net.HttpURLConnection
import java.net.URL
import java.util.Calendar

/**
 * Avvia gli aggiornamenti delle app Juniores, Femminile e Film su GitHub (workflow_dispatch),
 * agli orari fissi o a richiesta. Il token GitHub resta solo sul telefono.
 */
object Aggiornamenti {
    private const val TAG = "Aggiornamenti"
    const val ORARIO = "it.dellovo.automazioni.AGGIORNA_ORARIO"
    const val ORA = "it.dellovo.automazioni.AGGIORNA_ORA"

    /** Ogni giorno alle 8, 11, 15, 18, 20: Juniores (comunicati e provvisori) e Femminile. */
    private val ORE_CALCIO = listOf(8 to 0, 11 to 0, 15 to 0, 18 to 0, 20 to 0)
    private val CALCIO = listOf(
        "calcio-cinema" to "juniores-comunicati.yml",
        "calcio-cinema" to "juniores-provvisori.yml",
        "femminile" to "aggiorna.yml",
    )
    /** Il martedì alle 20:37: Film. */
    private val FILM = listOf("calcio-cinema" to "uscite-cinema-dvd.yml")

    /** Prossimo orario (ms) e cosa avviare. */
    private fun prossimo(dopo: Long): Pair<Long, Boolean> {
        var migliore = Long.MAX_VALUE; var film = false
        for (giorno in 0..7) {
            for ((h, m) in ORE_CALCIO + listOf(20 to 37)) {
                val c = Calendar.getInstance().apply {
                    timeInMillis = dopo; add(Calendar.DAY_OF_YEAR, giorno)
                    set(Calendar.HOUR_OF_DAY, h); set(Calendar.MINUTE, m); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                }
                val eFilm = h == 20 && m == 37
                if (eFilm && c.get(Calendar.DAY_OF_WEEK) != Calendar.TUESDAY) continue
                if (c.timeInMillis > dopo && c.timeInMillis < migliore) { migliore = c.timeInMillis; film = eFilm }
            }
        }
        return migliore to film
    }

    fun programma(ctx: Context) {
        val prefs = Prefs(ctx)
        val alarm = ctx.getSystemService(AlarmManager::class.java)
        val pi = PendingIntent.getBroadcast(ctx, 3, Intent(ctx, AggiornaReceiver::class.java).setAction(ORARIO),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        alarm.cancel(pi)
        if (!prefs.aggAttivo || prefs.ghToken.isBlank()) { prefs.aggProssimo = 0; return }
        val (t, _) = prossimo(System.currentTimeMillis())
        prefs.aggProssimo = t
        if (Azioni.puoSveglieEsatte(ctx)) alarm.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, pi)
        else alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, pi)
    }

    /** Quale gruppo avviare all'orario appena scattato (tolleranza di qualche minuto). */
    fun cosaOra(): List<Pair<String, String>> {
        val c = Calendar.getInstance()
        val film = c.get(Calendar.DAY_OF_WEEK) == Calendar.TUESDAY && c.get(Calendar.HOUR_OF_DAY) == 20 && c.get(Calendar.MINUTE) in 30..59
        return if (film) FILM else CALCIO
    }

    fun tutti() = CALCIO + FILM

    /** Chiama GitHub (in un thread). Restituisce il riepilogo. */
    fun avvia(ctx: Context, lista: List<Pair<String, String>>): String {
        val token = Prefs(ctx).ghToken.trim()
        if (token.isEmpty()) return "manca il token GitHub"
        var ok = 0; val errori = mutableListOf<String>()
        for ((repo, wf) in lista) {
            try {
                val c = URL("https://api.github.com/repos/maurodellovo/$repo/actions/workflows/$wf/dispatches").openConnection() as HttpURLConnection
                c.requestMethod = "POST"; c.connectTimeout = 15_000; c.readTimeout = 15_000; c.doOutput = true
                c.setRequestProperty("Authorization", "Bearer $token")
                c.setRequestProperty("Accept", "application/vnd.github+json")
                c.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                c.setRequestProperty("Content-Type", "application/json")
                c.outputStream.use { it.write("""{"ref":"main"}""".toByteArray()) }
                val codice = c.responseCode
                c.disconnect()
                if (codice == 204) ok++ else errori += when (codice) {
                    401 -> "token non valido o scaduto"
                    403, 404 -> "token senza permesso Actions su $repo"
                    else -> "$wf: errore $codice"
                }
            } catch (e: Exception) {
                Log.w(TAG, e); errori += "nessuna connessione"
            }
        }
        val testo = if (errori.isEmpty()) "Aggiornamenti avviati ($ok)" else "Avviati $ok di ${lista.size}: ${errori.distinct().joinToString(", ")}"
        Prefs(ctx).aggUltimo = Azioni.ora() + " · " + testo
        return testo
    }
}

class AggiornaReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val fine = goAsync()
        val manuale = intent.action == Aggiornamenti.ORA
        Thread {
            try {
                val lista = if (manuale) Aggiornamenti.tutti() else Aggiornamenti.cosaOra()
                val esito = Aggiornamenti.avvia(ctx, lista)
                if (manuale) android.os.Handler(android.os.Looper.getMainLooper()).post {
                    Toast.makeText(ctx, esito, Toast.LENGTH_LONG).show()
                }
            } finally {
                if (!manuale) Aggiornamenti.programma(ctx)
                fine.finish()
            }
        }.start()
    }
}

/** Widget 1×1 "Aggiorna": avvia subito tutti gli aggiornamenti. */
class AggiornaWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, am: AppWidgetManager, ids: IntArray) {
        val v = RemoteViews(ctx.packageName, R.layout.widget_aggiorna)
        val pi = PendingIntent.getBroadcast(ctx, 9, Intent(ctx, AggiornaReceiver::class.java).setAction(Aggiornamenti.ORA),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        v.setOnClickPendingIntent(R.id.sfondo, pi)
        am.updateAppWidget(ids, v)
    }
}
