package it.dellovo.automazioni

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.Log
import android.widget.RemoteViews
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/** Widget meteo orario di Finale Emilia (dati Open-Meteo), striscia di 6 ore con frecce. */
object Meteo {
    private const val LAT = 44.8303
    private const val LON = 11.2938
    private const val P = "meteo"
    private const val CELLE = 6
    const val AZ_SX = "it.dellovo.automazioni.METEO_SX"
    const val AZ_DX = "it.dellovo.automazioni.METEO_DX"
    const val AZ_REFRESH = "it.dellovo.automazioni.METEO_REFRESH"
    private val URL_API = "https://api.open-meteo.com/v1/forecast?latitude=$LAT&longitude=$LON" +
        "&hourly=temperature_2m,weather_code,precipitation,is_day&timezone=Europe/Rome&forecast_days=2"

    private fun sp(ctx: Context) = ctx.getSharedPreferences(P, Context.MODE_PRIVATE)

    // ── scarico dati (in un thread) ──
    private fun scarica(ctx: Context): Boolean {
        return try {
            val c = URL(URL_API).openConnection() as HttpURLConnection
            c.connectTimeout = 10000; c.readTimeout = 15000
            c.setRequestProperty("Accept", "application/json")
            val code = c.responseCode
            if (code != 200) { c.disconnect(); return false }
            val txt = c.inputStream.bufferedReader().use { it.readText() }
            c.disconnect()
            JSONObject(txt).getJSONObject("hourly")  // verifica che sia valido
            sp(ctx).edit().putString("dati", txt).putLong("quando", System.currentTimeMillis()).putInt("offset", 0).apply()
            true
        } catch (e: Exception) { Log.w("Meteo", e); false }
    }

    /** Aggiorna tutti i widget: mostra subito la cache, poi se serve scarica e ridisegna. */
    fun aggiorna(ctx: Context, forzaScarico: Boolean = false) {
        disegnaTutti(ctx)
        val vecchia = System.currentTimeMillis() - sp(ctx).getLong("quando", 0L) > 20 * 60_000L
        if (forzaScarico || sp(ctx).getString("dati", null) == null || vecchia)
            Thread { if (scarica(ctx)) disegnaTutti(ctx) }.start()
    }

    /** Riporta la striscia all'ora attuale. */
    fun inizioOra(ctx: Context) { sp(ctx).edit().putInt("offset", 0).apply() }

    fun spostaOffset(ctx: Context, delta: Int) {
        val o = sp(ctx).getInt("offset", 0) + delta
        sp(ctx).edit().putInt("offset", o).apply()
        disegnaTutti(ctx)
    }

    private fun disegnaTutti(ctx: Context) {
        val am = AppWidgetManager.getInstance(ctx)
        val ids = am.getAppWidgetIds(ComponentName(ctx, MeteoWidget::class.java))
        if (ids.isEmpty()) return
        val v = componi(ctx)
        am.updateAppWidget(ids, v)
    }

    private fun pi(ctx: Context, azione: String, rc: Int) = PendingIntent.getBroadcast(ctx, rc,
        Intent(ctx, MeteoReceiver::class.java).setAction(azione),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    private val idOra = intArrayOf(R.id.ora0,R.id.ora1,R.id.ora2,R.id.ora3,R.id.ora4,R.id.ora5)
    private val idIco = intArrayOf(R.id.ico0,R.id.ico1,R.id.ico2,R.id.ico3,R.id.ico4,R.id.ico5)
    private val idTemp = intArrayOf(R.id.temp0,R.id.temp1,R.id.temp2,R.id.temp3,R.id.temp4,R.id.temp5)
    private val idRain = intArrayOf(R.id.rain0,R.id.rain1,R.id.rain2,R.id.rain3,R.id.rain4,R.id.rain5)

    private fun componi(ctx: Context): RemoteViews {
        val v = RemoteViews(ctx.packageName, R.layout.widget_meteo)
        v.setOnClickPendingIntent(R.id.sx, pi(ctx, AZ_SX, 61))
        v.setOnClickPendingIntent(R.id.dx, pi(ctx, AZ_DX, 62))
        v.setOnClickPendingIntent(R.id.giorno, pi(ctx, AZ_REFRESH, 63))
        v.setOnClickPendingIntent(R.id.sfondo, pi(ctx, AZ_REFRESH, 64))
        val dati = sp(ctx).getString("dati", null)
        if (dati == null) {
            for (i in 0 until CELLE) { v.setTextViewText(idOra[i], "—"); v.setTextViewText(idTemp[i], ""); v.setTextViewText(idRain[i], ""); v.setImageViewResource(idIco[i], R.drawable.ic_m_nuvoloso) }
            v.setTextViewText(R.id.giorno, "Tocca il nome")
            return v
        }
        try {
            val h = JSONObject(dati).getJSONObject("hourly")
            val time = h.getJSONArray("time"); val temp = h.getJSONArray("temperature_2m")
            val code = h.getJSONArray("weather_code"); val prec = h.getJSONArray("precipitation")
            val day = h.getJSONArray("is_day")
            val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm", Locale.ITALY).apply { timeZone = TimeZone.getTimeZone("Europe/Rome") }
            val ora = System.currentTimeMillis()
            var nowIdx = 0
            for (i in 0 until time.length()) { val t = fmt.parse(time.getString(i))?.time ?: 0L; if (t <= ora) nowIdx = i }
            val n = time.length()
            // offset limitato così la finestra resta dentro i dati
            var off = sp(ctx).getInt("offset", 0)
            val start = (nowIdx + off).coerceIn(0, maxOf(0, n - CELLE))
            off = start - nowIdx; sp(ctx).edit().putInt("offset", off).apply()
            val cal = Calendar.getInstance(TimeZone.getTimeZone("Europe/Rome"))
            for (i in 0 until CELLE) {
                val idx = start + i
                if (idx >= n) { v.setTextViewText(idOra[i], ""); v.setTextViewText(idTemp[i], ""); v.setTextViewText(idRain[i], ""); v.setViewVisibility(idIco[i], android.view.View.INVISIBLE); continue }
                v.setViewVisibility(idIco[i], android.view.View.VISIBLE)
                val d = fmt.parse(time.getString(idx)); cal.time = d!!
                val hh = cal.get(Calendar.HOUR_OF_DAY)
                v.setTextViewText(idOra[i], if (idx == nowIdx) "Adesso" else String.format("%02d:00", hh))
                v.setTextViewText(idTemp[i], "${Math.round(temp.getDouble(idx))}°")
                v.setImageViewResource(idIco[i], icona(code.getInt(idx), day.getInt(idx) == 1))
                val mm = prec.optDouble(idx, 0.0)
                v.setTextViewText(idRain[i], if (mm >= 0.05) String.format(Locale.ITALY, "%.1f", mm) else "")
            }
            // etichetta giorno della prima cella visibile
            val dStart = fmt.parse(time.getString(start)); cal.time = dStart!!
            v.setTextViewText(R.id.giorno, etichettaGiorno(cal))
        } catch (e: Exception) { Log.w("Meteo", e) }
        return v
    }

    private fun etichettaGiorno(c: Calendar): String {
        val oggi = Calendar.getInstance(TimeZone.getTimeZone("Europe/Rome"))
        val g = c.get(Calendar.DAY_OF_YEAR) - oggi.get(Calendar.DAY_OF_YEAR)
        return when (g) { 0 -> "Oggi"; 1 -> "Domani"; else -> SimpleDateFormat("EEE d", Locale.ITALY).format(c.time) }
    }

    private fun icona(code: Int, giorno: Boolean): Int = when (code) {
        0 -> if (giorno) R.drawable.ic_m_sereno else R.drawable.ic_m_notte
        1, 2 -> if (giorno) R.drawable.ic_m_poco else R.drawable.ic_m_notte_poco
        3 -> R.drawable.ic_m_coperto
        45, 48 -> R.drawable.ic_m_nebbia
        71, 73, 75, 77, 85, 86 -> R.drawable.ic_m_neve
        95, 96, 99 -> R.drawable.ic_m_temporale
        51,53,55,56,57,61,63,65,66,67,80,81,82 -> R.drawable.ic_m_pioggia
        else -> R.drawable.ic_m_nuvoloso
    }
}

class MeteoWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, am: AppWidgetManager, ids: IntArray) { Meteo.inizioOra(ctx); Meteo.aggiorna(ctx) }
    override fun onEnabled(ctx: Context) { Meteo.inizioOra(ctx); Meteo.aggiorna(ctx, true) }
}

class MeteoReceiver : android.content.BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        when (intent.action) {
            Meteo.AZ_SX -> Meteo.spostaOffset(ctx, -6)
            Meteo.AZ_DX -> Meteo.spostaOffset(ctx, 6)
            Meteo.AZ_REFRESH -> Meteo.aggiorna(ctx, true)
        }
    }
}
