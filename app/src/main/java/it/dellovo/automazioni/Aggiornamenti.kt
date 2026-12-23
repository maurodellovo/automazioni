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
 * Avvia gli aggiornamenti delle app Juniores, Femminile, Film, Basket e Raccolta differenziata su GitHub (workflow_dispatch),
 * agli orari fissi o a richiesta. Il token GitHub resta solo sul telefono.
 */
object Aggiornamenti {
    private const val TAG = "Aggiornamenti"
    const val ORARIO = "it.dellovo.automazioni.AGGIORNA_ORARIO"
    const val ORA = "it.dellovo.automazioni.AGGIORNA_ORA"

    /** Le app, con i workflow da avviare e gli orari predefiniti. */
    data class App(val id: String, val nome: String, val workflow: List<Pair<String, String>>, val orariBase: String, val giorniBase: Set<Int>,
                   val pagina: String? = null)
    /** Girone del Basket Finale Emilia (Under 13 CSI Modena): il sito blocca i server di GitHub, quindi la pagina la legge il telefono. */
    const val CSI = "https://live.centrosportivoitaliano.it/26/Pallacanestro/Emilia-Romagna/Modena/C36577/G288716-b-della-bassa/"
    val APP = listOf(
        App("juniores", "Juniores", listOf("calcio-cinema" to "juniores-comunicati.yml", "calcio-cinema" to "juniores-provvisori.yml"),
            "8:00,11:00,15:00,18:00,20:00", (1..7).toSet()),
        App("femminile", "Femminile", listOf("femminile" to "aggiorna.yml"), "8:00,11:00,15:00,18:00,20:00", (1..7).toSet()),
        App("film", "Film", listOf("calcio-cinema" to "uscite-cinema-dvd.yml"), "20:37", setOf(Calendar.TUESDAY)),
        App("raccolta", "Raccolta", listOf("calcio-cinema" to "raccolta.yml"), "19:43", setOf(Calendar.MONDAY)),
        App("basket", "Basket", listOf("basket" to "aggiorna.yml"), "19:30,22:30",
            setOf(Calendar.SATURDAY, Calendar.SUNDAY, Calendar.MONDAY), pagina = CSI),
    )

    /** Orari dell'app in minuti dalla mezzanotte, ordinati. */
    fun orari(ctx: Context, a: App): List<Int> =
        Prefs(ctx).leggi("orari_" + a.id, a.orariBase).split(",").mapNotNull { t ->
            val p = t.trim().split(":"); val h = p.getOrNull(0)?.toIntOrNull(); val m = p.getOrNull(1)?.toIntOrNull() ?: 0
            if (h != null && h in 0..23 && m in 0..59) h * 60 + m else null
        }.distinct().sorted()

    fun salvaOrari(ctx: Context, a: App, minuti: List<Int>) =
        Prefs(ctx).scrivi("orari_" + a.id, minuti.distinct().sorted().joinToString(",") { "%d:%02d".format(it / 60, it % 60) })

    /** Giorni (Calendar.DAY_OF_WEEK: 1 = domenica … 7 = sabato). */
    fun giorni(ctx: Context, a: App): Set<Int> =
        Prefs(ctx).leggi("giorni_" + a.id, a.giorniBase.joinToString(",")).split(",").mapNotNull { it.trim().toIntOrNull() }.toSet()

    fun salvaGiorni(ctx: Context, a: App, g: Set<Int>) = Prefs(ctx).scrivi("giorni_" + a.id, g.sorted().joinToString(","))

    fun fmt(min: Int) = "%d:%02d".format(min / 60, min % 60)

    /** Prossimo orario (ms) e le app da aggiornare in quel momento. */
    private fun prossimo(ctx: Context, dopo: Long): Pair<Long, List<App>> {
        var migliore = Long.MAX_VALUE; var quali = mutableListOf<App>()
        for (a in APP) {
            val gg = giorni(ctx, a)
            for (giorno in 0..7) for (min in orari(ctx, a)) {
                val c = Calendar.getInstance().apply {
                    timeInMillis = dopo; add(Calendar.DAY_OF_YEAR, giorno)
                    set(Calendar.HOUR_OF_DAY, min / 60); set(Calendar.MINUTE, min % 60); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                }
                if (c.get(Calendar.DAY_OF_WEEK) !in gg || c.timeInMillis <= dopo) continue
                when {
                    c.timeInMillis < migliore -> { migliore = c.timeInMillis; quali = mutableListOf(a) }
                    c.timeInMillis == migliore && a !in quali -> quali += a
                }
            }
        }
        return migliore to quali
    }

    fun programma(ctx: Context) {
        val prefs = Prefs(ctx)
        val alarm = ctx.getSystemService(AlarmManager::class.java)
        val base = Intent(ctx, AggiornaReceiver::class.java).setAction(ORARIO)
        alarm.cancel(PendingIntent.getBroadcast(ctx, 3, base, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        if (!prefs.aggAttivo || prefs.ghToken.isBlank()) { prefs.aggProssimo = 0; return }
        val (t, quali) = prossimo(ctx, System.currentTimeMillis())
        if (t == Long.MAX_VALUE) { prefs.aggProssimo = 0; return }
        prefs.aggProssimo = t
        prefs.aggProssimeApp = quali.joinToString(", ") { it.nome }
        val pi = PendingIntent.getBroadcast(ctx, 3, base.putExtra("app", quali.map { it.id }.toTypedArray()),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        if (Azioni.puoSveglieEsatte(ctx)) alarm.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, pi)
        else alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, pi)
    }

    /** App indicate (tutte se null). */
    fun app(ids: Array<String>?): List<App> = APP.filter { ids == null || it.id in ids }

    private fun gh(url: String, token: String, metodo: String = "GET", corpo: String? = null): Pair<Int, String> {
        val c = URL(url).openConnection() as HttpURLConnection
        c.requestMethod = metodo; c.connectTimeout = 15_000; c.readTimeout = 30_000
        c.setRequestProperty("Authorization", "Bearer $token")
        c.setRequestProperty("Accept", "application/vnd.github+json")
        c.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
        if (corpo != null) { c.doOutput = true; c.setRequestProperty("Content-Type", "application/json"); c.outputStream.use { it.write(corpo.toByteArray()) } }
        val codice = c.responseCode
        val testo = try { (if (codice < 400) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() } ?: "" } catch (e: Exception) { "" }
        c.disconnect()
        return codice to testo
    }

    /** Legge dal telefono la pagina del girone (una lettura, identificandosi) e la salva nel repository, se è cambiata.
     *  Restituisce null se tutto ok, altrimenti l'errore. */
    fun caricaPagina(ctx: Context, a: App, token: String): String? {
        val url = a.pagina ?: return null
        val html = try {
            val c = URL(url).openConnection() as HttpURLConnection
            c.connectTimeout = 15_000; c.readTimeout = 30_000
            c.setRequestProperty("User-Agent", "Automazioni/1.0 (app personale Android)")
            val codice = c.responseCode
            if (codice != 200) return "${a.nome}: il sito CSI ha risposto $codice"
            c.inputStream.bufferedReader().use { it.readText() }
        } catch (e: Exception) { Log.w(TAG, e); return "${a.nome}: sito CSI non raggiungibile" }
        // solo la struttura utile: niente script, stili, icone e spazi doppi
        val pulita = html.replace(Regex("<(script|style|svg|noscript)\\b.*?</\\1>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)), "")
            .replace(Regex("<!--.*?-->", RegexOption.DOT_MATCHES_ALL), "").replace(Regex("[ \\t]+"), " ").replace(Regex("\\s*\\n\\s*"), "\n")
        if (!pulita.contains("Finale Emilia")) return "${a.nome}: pagina CSI senza dati (forse un controllo anti-bot)"
        val impronta = java.security.MessageDigest.getInstance("SHA-1").digest(pulita.toByteArray()).joinToString("") { "%02x".format(it) }
        val prefs = Prefs(ctx)
        if (prefs.leggi("impronta_" + a.id, "") == impronta) return null
        val repo = a.workflow.first().first
        val api = "https://api.github.com/repos/maurodellovo/$repo/contents/dati/girone.html"
        val (cg, tg) = gh(api, token)
        if (cg == 401) return "token non valido o scaduto"
        if (cg == 403) return "token senza permesso Contents su $repo"
        val sha = if (cg == 200) try { org.json.JSONObject(tg).optString("sha").ifEmpty { null } } catch (e: Exception) { null } else null
        val b64 = android.util.Base64.encodeToString(pulita.toByteArray(), android.util.Base64.NO_WRAP)
        val corpo = org.json.JSONObject().put("message", "${a.nome}: pagina CSI dal telefono").put("content", b64)
        if (sha != null) corpo.put("sha", sha)
        val (cp, _) = gh(api, token, "PUT", corpo.toString())
        return when (cp) {
            200, 201 -> { prefs.scrivi("impronta_" + a.id, impronta); null }
            401 -> "token non valido o scaduto"
            403, 404 -> "token senza permesso Contents su $repo"
            else -> "${a.nome}: salvataggio non riuscito ($cp)"
        }
    }

    /** Chiama GitHub (in un thread). Restituisce il riepilogo. */
    fun avvia(ctx: Context, app: List<App>): String {
        val token = Prefs(ctx).ghToken.trim()
        if (token.isEmpty()) return "manca il token GitHub"
        var ok = 0; val errori = mutableListOf<String>()
        for (a in app) if (a.pagina != null) caricaPagina(ctx, a, token)?.let { errori += it }
        val lista = app.flatMap { it.workflow }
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
                val app = Aggiornamenti.app(if (manuale) null else intent.getStringArrayExtra("app") ?: arrayOf())
                val esito = Aggiornamenti.avvia(ctx, app)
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
