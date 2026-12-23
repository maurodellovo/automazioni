package it.dellovo.automazioni

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.util.Log
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Comando del cancello in Home Assistant (API REST con token di lunga durata).
 * Indirizzo, entità e token restano solo sul telefono.
 */
object HomeAssistant {
    private const val CANALE = "cancello"

    fun configurato(ctx: Context): Boolean = Prefs(ctx).let { it.haUrl.isNotBlank() && it.haToken.isNotBlank() && it.haEntita.contains('.') }

    /** Attiva lo switch del cancello. Da chiamare fuori dal thread principale. Restituisce l'esito. */
    fun attivaCancello(ctx: Context): String {
        val p = Prefs(ctx)
        if (!configurato(ctx)) return "cancello: Home Assistant non configurato"
        val entita = p.haEntita.trim()
        val dominio = entita.substringBefore('.')
        val servizio = when (dominio) { "button", "input_button" -> "press"; "script", "scene" -> "turn_on"; else -> "toggle" }
        val base = p.haUrl.trim().trimEnd('/')
        return try {
            val c = URL("$base/api/services/$dominio/$servizio").openConnection() as HttpURLConnection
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

    fun notifica(ctx: Context, esito: String) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CANALE, "Cancello", NotificationManager.IMPORTANCE_DEFAULT))
        val ok = esito == "cancello attivato"
        nm.notify(45, Notification.Builder(ctx, CANALE)
            .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
            .setContentTitle(if (ok) "🚪 Cancello attivato" else "🚪 Cancello non attivato")
            .setContentText(if (ok) "Arrivato a Casa" else esito.removePrefix("cancello: "))
            .setAutoCancel(true).build())
    }
}
