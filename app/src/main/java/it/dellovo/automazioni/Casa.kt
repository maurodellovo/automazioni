package it.dellovo.automazioni

import android.app.Activity
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.RemoteViews
import android.widget.Toast

/** Widget 1×1 "Casa": un tocco accende la Posizione (se c'è il permesso) e avvia la navigazione in auto verso casa. */
class CasaWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, am: AppWidgetManager, ids: IntArray) {
        val v = RemoteViews(ctx.packageName, R.layout.widget_casa)
        val pi = PendingIntent.getActivity(ctx, 8, Intent(ctx, VaiACasa::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        v.setOnClickPendingIntent(R.id.sfondo, pi)
        am.updateAppWidget(ids, v)
    }
}

/** Attività invisibile: legge l'indirizzo al momento del tocco e apre la navigazione. */
class VaiACasa : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val indirizzo = Prefs(this).casa.trim()
        if (indirizzo.isEmpty()) {
            Toast.makeText(this, "Scrivi l'indirizzo di casa nell'app Automazioni", Toast.LENGTH_LONG).show()
            startActivity(Intent(this, MainActivity::class.java))
        } else {
            if (Azioni.haImpostazioniProtette(this) && !Azioni.posizioneAccesa(this)) Azioni.posizione(this, true)
            val q = Uri.encode(indirizzo)
            val maps = Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=$q&mode=d"))
                .setPackage("com.google.android.apps.maps")
            try { startActivity(maps) } catch (e: Exception) {
                // senza Google Maps: qualsiasi app di mappe
                try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=$q"))) }
                catch (e2: Exception) { Toast.makeText(this, "Nessuna app di navigazione trovata", Toast.LENGTH_LONG).show() }
            }
        }
        finish()
    }
}
