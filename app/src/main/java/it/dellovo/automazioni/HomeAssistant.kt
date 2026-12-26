package it.dellovo.automazioni

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Comando del cancello in Home Assistant (API REST con token di lunga durata).
 * Indirizzo, entità e token restano solo sul telefono.
 */
object HomeAssistant {
    fun configurato(ctx: Context): Boolean = Prefs(ctx).let { it.haUrl.isNotBlank() && it.haToken.isNotBlank() && it.haEntita.contains('.') }

    /** Chiama un servizio di Home Assistant su un'entità; restituisce il codice HTTP. */
    private fun servizio(p: Prefs, dominio: String, servizio: String, entita: String): Int {
        val base = p.haUrl.trim().trimEnd('/')
        val c = URL("$base/api/services/$dominio/$servizio").openConnection() as HttpURLConnection
        c.requestMethod = "POST"; c.connectTimeout = 10_000; c.readTimeout = 15_000; c.doOutput = true
        c.setRequestProperty("Authorization", "Bearer ${p.haToken.trim()}")
        c.setRequestProperty("Content-Type", "application/json")
        c.outputStream.use { it.write(JSONObject().put("entity_id", entita).toString().toByteArray()) }
        return c.responseCode.also { c.disconnect() }
    }

    /** Attiva lo switch del cancello (prima spegne l'entità indicata, es. input_boolean.arresta).
     *  Da chiamare fuori dal thread principale. Restituisce l'esito. */
    fun attivaCancello(ctx: Context): String {
        val p = Prefs(ctx)
        if (!configurato(ctx)) return "cancello: Home Assistant non configurato"
        val entita = p.haEntita.trim()
        val dominio = entita.substringBefore('.')
        val serv = when (dominio) { "button", "input_button" -> "press"; "script", "scene" -> "turn_on"; "automation" -> "trigger"; else -> "toggle" }
        val prima = p.haPrima.trim()
        return try {
            if (prima.contains('.')) {
                val cp = servizio(p, prima.substringBefore('.'), "turn_off", prima)
                if (cp == 401) return "cancello: token non valido"
                if (cp !in 200..201) return "cancello: non riesco a spegnere $prima ($cp)"
            }
            val c = URL("${p.haUrl.trim().trimEnd('/')}/api/services/$dominio/$serv").openConnection() as HttpURLConnection
            c.requestMethod = "POST"; c.connectTimeout = 10_000; c.readTimeout = 15_000; c.doOutput = true
            c.setRequestProperty("Authorization", "Bearer ${p.haToken.trim()}")
            c.setRequestProperty("Content-Type", "application/json")
            c.outputStream.use { it.write(JSONObject().put("entity_id", entita).toString().toByteArray()) }
            when (val codice = c.responseCode) {
                200, 201 -> "cancello attivato"
                401 -> "cancello: token non valido"
                404 -> "cancello: entità o indirizzo non trovati"
                else -> "cancello: errore $codice"
            }.also { c.disconnect() }
        } catch (e: Exception) {
            Log.w("HomeAssistant", e)
            "cancello: Home Assistant non raggiungibile"
        }
    }

    // ---- attesa prima del cancello: notifica con conto alla rovescia e pulsante Annulla
    private const val CANALE = "cancello_v2"   // silenzioso: il suono lo dà suona(), così parte sempre
    private const val ID_NOTIFICA = 45
    const val AZ_VIA = "it.dellovo.automazioni.CANCELLO_VIA"
    const val AZ_ANNULLA = "it.dellovo.automazioni.CANCELLO_ANNULLA"

    private fun pi(ctx: Context, azione: String) = PendingIntent.getBroadcast(ctx, if (azione == AZ_VIA) 451 else 452,
        Intent(ctx, CancelloReceiver::class.java).setAction(azione), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    /** All'arrivo: con attesa > 0 mostra la notifica e programma il comando; senza attesa lo dà subito. */
    fun programmaCancello(ctx: Context, motivo: String): String {
        val sec = Prefs(ctx).haAttesa
        if (sec <= 0) return attivaCancello(ctx)
        if (!configurato(ctx)) return "cancello: Home Assistant non configurato"
        val quando = System.currentTimeMillis() + sec * 1000L
        val am = ctx.getSystemService(AlarmManager::class.java)
        if (Azioni.puoSveglieEsatte(ctx)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, quando, pi(ctx, AZ_VIA))
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, quando, pi(ctx, AZ_VIA))
        CancelloActivity.segna(ctx, quando, motivo)
        val schermo = PendingIntent.getActivity(ctx, 453, CancelloActivity.intent(ctx),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.deleteNotificationChannel("cancello")
        nm.createNotificationChannel(NotificationChannel(CANALE, "Cancello", NotificationManager.IMPORTANCE_HIGH).apply {
            setSound(null, null); enableVibration(false)
        })
        suona(ctx)
        nm.notify(ID_NOTIFICA, Notification.Builder(ctx, CANALE)
            .setSmallIcon(R.drawable.ic_cancello)
            .setContentTitle("Cancello tra $sec secondi")
            .setContentText("$motivo · tocca Annulla per non attivarlo")
            .setWhen(quando).setShowWhen(true).setUsesChronometer(true).setChronometerCountDown(true)
            .setTimeoutAfter(sec * 1000L + 2000L)
            .setOngoing(true).setCategory(Notification.CATEGORY_ALARM)
            .setFullScreenIntent(schermo, true).setContentIntent(schermo)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .addAction(Notification.Action.Builder(null, "Annulla", pi(ctx, AZ_ANNULLA)).build())
            .build())
        // con "Mostra sopra altre app" si apre subito anche a telefono sbloccato (altrimenti resta l'avviso in alto)
        if (android.provider.Settings.canDrawOverlays(ctx))
            try { ctx.startActivity(CancelloActivity.intent(ctx)) } catch (e: Exception) { Log.w("HomeAssistant", e) }
        return "cancello tra $sec s"
    }

    /** Suono di notifica predefinito + breve vibrazione (rispetta silenzioso/vibrazione del telefono). */
    fun suona(ctx: Context) {
        try {
            val uri = android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_NOTIFICATION)
            android.media.RingtoneManager.getRingtone(ctx, uri)?.apply {
                audioAttributes = android.media.AudioAttributes.Builder()
                    .setUsage(android.media.AudioAttributes.USAGE_NOTIFICATION_EVENT)
                    .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
                play()
            }
            val am = ctx.getSystemService(android.media.AudioManager::class.java)
            if (am.ringerMode != android.media.AudioManager.RINGER_MODE_SILENT)
                @Suppress("DEPRECATION") (ctx.getSystemService(Context.VIBRATOR_SERVICE) as android.os.Vibrator)
                    .vibrate(android.os.VibrationEffect.createWaveform(longArrayOf(0, 300, 150, 300), -1))
        } catch (e: Exception) { Log.w("HomeAssistant", e) }
    }

    fun annulla(ctx: Context) {
        CancelloActivity.azzera(ctx)
        ctx.getSystemService(AlarmManager::class.java).cancel(pi(ctx, AZ_VIA))
        ctx.getSystemService(NotificationManager::class.java).cancel(ID_NOTIFICA)
    }
}

/** Scadenza dell'attesa (attiva il cancello) o tocco su Annulla. */
class CancelloReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        when (intent.action) {
            HomeAssistant.AZ_ANNULLA -> {
                HomeAssistant.annulla(ctx)
                Luoghi.scriviUltimo(ctx, Azioni.ora() + " · cancello annullato")
            }
            HomeAssistant.AZ_VIA -> {
                ctx.getSystemService(NotificationManager::class.java).cancel(45)
                CancelloActivity.azzera(ctx)
                val fine = goAsync()
                Thread {
                    val esito = try { HomeAssistant.attivaCancello(ctx) } catch (e: Exception) { "cancello: errore" }
                    Luoghi.scriviUltimo(ctx, Azioni.ora() + " · " + esito)
                    fine.finish()
                }.start()
            }
        }
    }
}
